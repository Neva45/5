package com.edu.payment.service;

import com.edu.payment.config.RabbitConfig;
import com.edu.payment.domain.PaymentTransactionEntity;
import com.edu.payment.repository.PaymentTransactionRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.rabbitmq.client.Channel;
import org.slf4j.Logger; import org.slf4j.LoggerFactory;
import org.springframework.amqp.core.*;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.atomic.*;

@Service
public class PaymentSagaListener {
    private static final Logger log = LoggerFactory.getLogger(PaymentSagaListener.class);
    private final PaymentTransactionRepository repo;
    private final RabbitTemplate rabbit;
    private final ObjectMapper om;
    private final TransactionTemplate tx;

    private final AtomicReference<String> defaultMode = new AtomicReference<>("SUCCESS");
    private final AtomicLong defaultDelayMs = new AtomicLong(4000L);
    private final AtomicBoolean refundEnabled = new AtomicBoolean(true);
    private final AtomicInteger debitCount = new AtomicInteger(0);
    private final AtomicInteger refundCount = new AtomicInteger(0);
    private final AtomicInteger refundFailedCount = new AtomicInteger(0);
    private final AtomicInteger duplicateIgnored = new AtomicInteger(0);

    public PaymentSagaListener(PaymentTransactionRepository r, RabbitTemplate rt, ObjectMapper m,
                               PlatformTransactionManager tm) {
        repo=r; rabbit=rt; om=m; tx=new TransactionTemplate(tm);
    }

    public void configure(String mode, Long delay, Boolean refund) {
        if (mode != null && !mode.isBlank()) defaultMode.set(mode.toUpperCase());
        if (delay != null) defaultDelayMs.set(delay);
        if (refund != null) refundEnabled.set(refund);
    }
    public void resetAll() {
        defaultMode.set("SUCCESS"); defaultDelayMs.set(4000L); refundEnabled.set(true);
        debitCount.set(0); refundCount.set(0); refundFailedCount.set(0); duplicateIgnored.set(0);
    }
    public Map<String, Object> state() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("defaultMode", defaultMode.get()); m.put("defaultDelayMs", defaultDelayMs.get());
        m.put("refundEnabled", refundEnabled.get()); m.put("debitCount", debitCount.get());
        m.put("refundCount", refundCount.get()); m.put("refundFailedCount", refundFailedCount.get());
        m.put("duplicateIgnored", duplicateIgnored.get());
        return m;
    }

    @RabbitListener(queues = RabbitConfig.COMMANDS_QUEUE)
    public void onCommand(Message msg, Channel ch) throws Exception {
        long tag = msg.getMessageProperties().getDeliveryTag();
        try {
            JsonNode n = om.readTree(new String(msg.getBody(), StandardCharsets.UTF_8));
            String type = n.path("commandType").asText();
            String cmdId = n.path("commandId").asText();
            String sagaId = n.path("sagaId").asText();
            Map<String, Object> reply;
            if ("DebitPaymentCommand".equals(type)) {
                BigDecimal amt = n.has("amount") && !n.get("amount").isNull()
                        ? new BigDecimal(n.path("amount").asText()) : new BigDecimal("12000.00");
                String mode = n.path("paymentMode").asText("");
                if (mode.isBlank()) mode = defaultMode.get();
                long delay = n.has("paymentDelayMs") && !n.get("paymentDelayMs").isNull()
                        ? n.path("paymentDelayMs").asLong() : defaultDelayMs.get();
                reply = handleDebit(cmdId, sagaId, n.path("userId").asLong(), amt, mode.toUpperCase(), delay);
            } else if ("RefundPaymentCommand".equals(type)) {
                reply = handleRefund(cmdId, n.path("originalDebitCommandId").asText(""),
                        sagaId, n.path("attempt").asInt(1));
            } else { ch.basicAck(tag, false); return; }
            publish(reply);
            ch.basicAck(tag, false);
        } catch (Exception ex) {
            log.error("Payment listener error: {}", ex.getMessage());
            ch.basicNack(tag, false, false);
        }
    }

    /**
     * Фикс race: сохраняем PENDING до sleep, чтобы refund мог увидеть платёж.
     * Финальный статус (PAID/DECLINED/REFUNDED) ставится в конце.
     */
    private Map<String, Object> handleDebit(String cmdId, String sagaId, long uid,
                                            BigDecimal amount, String mode, long delay) throws InterruptedException {
        Optional<PaymentTransactionEntity> existing = repo.findById(cmdId);
        if (existing.isPresent()) {
            duplicateIgnored.incrementAndGet();
            PaymentTransactionEntity t = existing.get();
            boolean ok = !"DECLINED".equals(t.getStatus());
            return reply(ok ? "PaymentSucceededReply" : "PaymentDeclinedReply",
                    cmdId, sagaId, ok, 1, "idempotent replay: " + t.getStatus());
        }

        // 1) Создаём PENDING-запись сразу
        tx.execute(s -> {
            repo.saveAndFlush(new PaymentTransactionEntity(cmdId, sagaId, uid, amount, "PENDING"));
            return null;
        });

        // 2) Симулируем задержку (уже после записи в БД)
        if ("DELAYED".equals(mode) && delay > 0) {
            log.info("Simulating delayed payment {}ms cmd={}", delay, cmdId);
            Thread.sleep(delay);
        }

        // 3) Финализируем
        return tx.execute(s -> {
            PaymentTransactionEntity t = repo.findById(cmdId).orElseThrow();
            if ("REFUND_REQUESTED".equals(t.getStatus())) {
                // Refund запрошен пока платёж был PENDING — считаем что деньги "вернулись"
                t.setStatus("REFUNDED");
                t.setRefundedAt(Instant.now());
            } else if ("DECLINED".equals(mode)) {
                t.setStatus("DECLINED");
            } else {
                t.setStatus("PAID");
            }
            repo.saveAndFlush(t);
            debitCount.incrementAndGet();
            boolean ok = !"DECLINED".equals(mode);
            return reply(ok ? "PaymentSucceededReply" : "PaymentDeclinedReply",
                    cmdId, sagaId, ok, 1, "DELAYED".equals(mode) ? "delayed" : "finalized");
        });
    }

    private Map<String, Object> handleRefund(String refundCmdId, String origDebitCmdId,
                                             String sagaId, int attempt) {
        return tx.execute(s -> {
            if (repo.findByRefundCommandId(refundCmdId).isPresent()) {
                duplicateIgnored.incrementAndGet();
                return reply("PaymentRefundedReply", refundCmdId, sagaId, true, attempt, "idempotent");
            }
            if (!refundEnabled.get()) {
                refundFailedCount.incrementAndGet();
                return reply("PaymentRefundFailedReply", refundCmdId, sagaId, false, attempt,
                        "refund disabled attempt " + attempt);
            }
            Optional<PaymentTransactionEntity> opt = !origDebitCmdId.isBlank()
                    ? repo.findById(origDebitCmdId)
                    : repo.findBySagaId(sagaId);
            if (opt.isPresent()) {
                PaymentTransactionEntity t = opt.get();
                switch (t.getStatus()) {
                    case "PAID" -> {
                        t.setStatus("REFUNDED"); t.setRefundCommandId(refundCmdId);
                        t.setRefundedAt(Instant.now()); repo.save(t); refundCount.incrementAndGet();
                    }
                    case "PENDING" -> {
                        // Платёж ещё в процессе. Помечаем REFUND_REQUESTED — handleDebit
                        // увидит флаг при финализации и переведёт в REFUNDED.
                        t.setStatus("REFUND_REQUESTED"); t.setRefundCommandId(refundCmdId);
                        repo.save(t); refundCount.incrementAndGet();
                    }
                    case "DECLINED" -> {
                        // Нечего возвращать, но фиксируем команду для идемпотентности.
                        t.setRefundCommandId(refundCmdId); repo.save(t);
                    }
                    case "REFUNDED", "REFUND_REQUESTED" -> duplicateIgnored.incrementAndGet();
                    default -> { }
                }
            }
            return reply("PaymentRefundedReply", refundCmdId, sagaId, true, attempt, "refunded");
        });
    }

    private Map<String, Object> reply(String type, String cmdId, String sagaId, boolean ok, int attempt, String detail) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("replyType", type); m.put("commandId", cmdId); m.put("sagaId", sagaId);
        m.put("success", ok); m.put("attempt", attempt); m.put("detail", detail);
        m.put("timestamp", Instant.now().toString());
        return m;
    }
    private void publish(Map<String, Object> r) throws Exception {
        MessageProperties p = new MessageProperties();
        p.setDeliveryMode(MessageDeliveryMode.PERSISTENT);
        p.setContentType(MessageProperties.CONTENT_TYPE_JSON);
        rabbit.send(RabbitConfig.SAGA_EXCHANGE, RabbitConfig.REPLIES_RK,
                new Message(om.writeValueAsBytes(r), p));
    }
}
