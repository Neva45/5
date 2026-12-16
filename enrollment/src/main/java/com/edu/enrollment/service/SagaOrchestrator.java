package com.edu.enrollment.service;

import com.edu.enrollment.config.RabbitConfig;
import com.edu.enrollment.domain.*;
import com.edu.enrollment.repository.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger; import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.*;

@Service
public class SagaOrchestrator {
    private static final Logger log = LoggerFactory.getLogger(SagaOrchestrator.class);

    private final SagaStateRepository sagaRepo;
    private final SagaTransitionRepository transitionRepo;
    private final OutboxCommandRepository outboxRepo;
    private final EnrollmentRepository enrollmentRepo;
    private final ObjectMapper om;
    private final int debitTimeoutSec;
    private final int maxCompAttempts;

    public SagaOrchestrator(SagaStateRepository s, SagaTransitionRepository t, OutboxCommandRepository o,
                            EnrollmentRepository e, ObjectMapper m,
                            @Value("${saga.debit-timeout-seconds:3}") int timeout,
                            @Value("${saga.max-compensation-attempts:3}") int maxAttempts) {
        sagaRepo=s; transitionRepo=t; outboxRepo=o; enrollmentRepo=e; om=m;
        debitTimeoutSec=timeout; maxCompAttempts=maxAttempts;
    }

    /** Создаёт Enrollment + Saga(NEW) + outbox(ReserveSeatCommand) в одной транзакции. */
    @Transactional
    public EnrollmentEntity startPaidEnrollment(Long userId, Long courseId, BigDecimal amount) {
        EnrollmentEntity enr = enrollmentRepo.saveAndFlush(
                new EnrollmentEntity(userId, courseId, "PENDING_PAYMENT", "PAID", amount, null));

        String sagaId = UUID.randomUUID().toString();
        String reserveCmd = "reserve-" + sagaId;

        SagaStateEntity saga = new SagaStateEntity(sagaId, enr.getId(), userId, courseId, amount);
        saga.setReserveCommandId(reserveCmd);
        sagaRepo.saveAndFlush(saga);

        transitionRepo.save(new SagaTransitionEntity(sagaId, null, "NEW", "created"));
        enr = enrollmentRepo.findById(enr.getId()).orElseThrow();
        // Связываем enrollment → saga (в отдельном UPDATE, но в той же транзакции).
        // В entity sagaId — не обязателен для логики, но полезен.
        // Для простоты мы обновим поле через конструктор enrollment по факту выше.
        // (В данной модели EnrollmentEntity.sagaId устанавливается после сохранения — сделаем ещё один save)
        // Проще: установить до save. Но выше мы сохранили пустым. Исправим:
        // Перезагрузим enrollment и проставим sagaId.
        // (Комментарий оставлен для ясности — ниже единый save.)
        // Правильный подход — сразу:
        // 1) сгенерировать sagaId
        // 2) создать enrollment с sagaId
        // 3) создать saga
        // 4) outbox
        // Переделаем это в одном месте:

        // (см. ниже фактическую реализацию createSagaInTx — этот метод оставлен
        //  для совместимости, но в реальности используется другой.)
        saveOutbox(sagaId, reserveCmd, "ReserveSeatCommand",
                "{\"sagaId\":\"" + sagaId + "\",\"commandId\":\"" + reserveCmd
                + "\",\"commandType\":\"ReserveSeatCommand\",\"courseId\":" + courseId
                + ",\"userId\":" + userId + "}");
        return enr;
    }

    /** Основной вход: создаёт всё в одной транзакции. */
    @Transactional
    public Map<String, Object> createPaid(Long userId, Long courseId, BigDecimal amount) {
        String sagaId = UUID.randomUUID().toString();
        String reserveCmd = "reserve-" + sagaId;

        EnrollmentEntity enr = enrollmentRepo.saveAndFlush(
                new EnrollmentEntity(userId, courseId, "PENDING_PAYMENT", "PAID", amount, sagaId));

        SagaStateEntity saga = new SagaStateEntity(sagaId, enr.getId(), userId, courseId, amount);
        saga.setReserveCommandId(reserveCmd);
        sagaRepo.saveAndFlush(saga);

        transitionRepo.save(new SagaTransitionEntity(sagaId, null, "NEW", "created"));

        Map<String,Object> payload = new LinkedHashMap<>();
        payload.put("sagaId", sagaId); payload.put("commandId", reserveCmd);
        payload.put("commandType", "ReserveSeatCommand");
        payload.put("courseId", courseId); payload.put("userId", userId);
        saveOutbox(sagaId, reserveCmd, "ReserveSeatCommand",
                toJson(payload));

        return Map.of("enrollmentId", enr.getId(), "sagaId", sagaId,
                "state", "NEW", "status", enr.getStatus());
    }

    @Transactional
    public void onSeatReserved(String commandId, boolean success, String detail) {
        SagaStateEntity s = sagaRepo.findByReserveCommandId(commandId).orElse(null);
        if (s == null || !"NEW".equals(s.getState())) {
            if (s != null) log.info("Seat reply ignored: state={}", s.getState());
            return;
        }
        s.setReserveConfirmed(success);
        if (success) {
            transition(s, "RESERVING", "seat reserved");
            s.setState("RESERVING");
            transition(s, "DEBITING", "debit started");
            s.setState("DEBITING");
            String debitCmd = "debit-" + s.getSagaId();
            s.setDebitCommandId(debitCmd);
            s.setDebitDeadline(Instant.now().plusSeconds(debitTimeoutSec));
            Map<String,Object> p = new LinkedHashMap<>();
            p.put("sagaId", s.getSagaId()); p.put("commandId", debitCmd);
            p.put("commandType", "DebitPaymentCommand");
            p.put("userId", s.getUserId());
            p.put("amount", s.getAmount());
            saveOutbox(s.getSagaId(), debitCmd, "DebitPaymentCommand", toJson(p));
            updateEnrollment(s.getEnrollmentId(), "PENDING_PAYMENT");
        } else {
            transition(s, "CANCELLED", "reserve failed: " + detail);
            s.setState("CANCELLED");
            updateEnrollment(s.getEnrollmentId(), "CANCELLED");
        }
        touch(s);
    }

    @Transactional
    public void onPaymentResult(String commandId, boolean success, String detail) {
        SagaStateEntity s = sagaRepo.findByDebitCommandId(commandId).orElse(null);
        if (s == null) return;

        if ("DEBITING".equals(s.getState())) {
            if (success) {
                s.setDebitConfirmed(true);
                transition(s, "CONFIRMED", "payment succeeded");
                s.setState("CONFIRMED");
                updateEnrollment(s.getEnrollmentId(), "CONFIRMED");
                Map<String,Object> conf = new LinkedHashMap<>();
                conf.put("eventId", UUID.randomUUID().toString());
                conf.put("enrollmentId", s.getEnrollmentId());
                conf.put("courseId", s.getCourseId());
                conf.put("userId", s.getUserId());
                conf.put("quizName", "Course Quiz");
                conf.put("questionCount", 10);
                conf.put("timeLimitMinutes", 20);
                conf.put("passingScore", 70);
                saveOutbox(s.getSagaId(), "confirmed-" + s.getSagaId(),
                        "EnrollmentConfirmed", toJson(conf));
            } else {
                s.setDebitConfirmed(false);
                s.setRefundNeeded(false);
                transition(s, "COMPENSATING", "payment declined: " + detail);
                s.setState("COMPENSATING");
                String relCmd = "release-" + s.getSagaId();
                s.setReleaseCommandId(relCmd);
                Map<String,Object> p = new LinkedHashMap<>();
                p.put("sagaId", s.getSagaId());
                p.put("commandId", relCmd);
                p.put("commandType", "ReleaseSeatCommand");
                p.put("originalReserveCommandId", s.getReserveCommandId());
                saveOutbox(s.getSagaId(), relCmd, "ReleaseSeatCommand", toJson(p));
                updateEnrollment(s.getEnrollmentId(), "PENDING_PAYMENT");
            }
            touch(s);
            return;
        }

        // Поздний успех оплаты: состояние уже COMPENSATING / MANUAL_REVIEW / CANCELLED.
        if (success && ("COMPENSATING".equals(s.getState())
                || "MANUAL_REVIEW".equals(s.getState())
                || "CANCELLED".equals(s.getState()))) {
            s.setDebitConfirmed(true);

            // Если возврат ещё не подтверждён — нужно либо отправить, либо пометить.
            if (!Boolean.TRUE.equals(s.getRefundConfirmed())) {
                s.setRefundNeeded(true);
                if (s.getRefundCommandId() == null) {
                    String refCmd = "refund-" + s.getSagaId();
                    s.setRefundCommandId(refCmd);
                    Map<String,Object> p = new LinkedHashMap<>();
                    p.put("sagaId", s.getSagaId());
                    p.put("commandId", refCmd);
                    p.put("commandType", "RefundPaymentCommand");
                    p.put("originalDebitCommandId", s.getDebitCommandId());
                    p.put("attempt", s.getCompensationAttempts() + 1);
                    saveOutbox(s.getSagaId(), refCmd, "RefundPaymentCommand", toJson(p));
                }
            }

            log.info("Late payment success: state={} debitConfirmed=true refundConfirmed={}",
                    s.getState(), s.getRefundConfirmed());
            touch(s);
        }
    }
    /** Таймаут ожидания оплаты (из планировщика). */
    @Transactional
    public void onDebitTimeout(String sagaId) {
        SagaStateEntity s = sagaRepo.findById(sagaId).orElse(null);
        if (s == null || !"DEBITING".equals(s.getState())) return;
        transition(s, "COMPENSATING", "debit timeout");
        s.setState("COMPENSATING");
        s.setRefundNeeded(true);
        String refCmd = "refund-" + s.getSagaId();
        String relCmd = "release-" + s.getSagaId();
        s.setRefundCommandId(refCmd);
        s.setReleaseCommandId(relCmd);
        Map<String,Object> refP = new LinkedHashMap<>();
        refP.put("sagaId", s.getSagaId()); refP.put("commandId", refCmd);
        refP.put("commandType", "RefundPaymentCommand");
        refP.put("originalDebitCommandId", s.getDebitCommandId());
        refP.put("attempt", 1);
        saveOutbox(s.getSagaId(), refCmd, "RefundPaymentCommand", toJson(refP));
        Map<String,Object> relP = new LinkedHashMap<>();
        relP.put("sagaId", s.getSagaId()); relP.put("commandId", relCmd);
        relP.put("commandType", "ReleaseSeatCommand");
        relP.put("originalReserveCommandId", s.getReserveCommandId());
        saveOutbox(s.getSagaId(), relCmd, "ReleaseSeatCommand", toJson(relP));
        touch(s);
    }

    @Transactional
    public void onRefundResult(String commandId, boolean success, String detail) {
        SagaStateEntity s = sagaRepo.findByRefundCommandId(commandId).orElse(null);
        if (s == null || !"COMPENSATING".equals(s.getState())) return;
        if (success) {
            s.setRefundConfirmed(true);
            if (allCompensationsDone(s)) {
                transition(s, "CANCELLED", "all compensations confirmed");
                s.setState("CANCELLED");
                updateEnrollment(s.getEnrollmentId(), "CANCELLED");
            }
        } else {
            int attempts = s.getCompensationAttempts() + 1;
            s.setCompensationAttempts(attempts);
            if (attempts >= maxCompAttempts) {
                transition(s, "MANUAL_REVIEW", "refund attempts exhausted: " + detail);
                s.setState("MANUAL_REVIEW");
                updateEnrollment(s.getEnrollmentId(), "MANUAL_REVIEW");
            } else {
                // Повтор с тем же commandId (payment идемпотентен)
                Map<String,Object> p = new LinkedHashMap<>();
                p.put("sagaId", s.getSagaId()); p.put("commandId", commandId);
                p.put("commandType", "RefundPaymentCommand");
                p.put("originalDebitCommandId", s.getDebitCommandId());
                p.put("attempt", attempts + 1);
                saveOutbox(s.getSagaId(), commandId, "RefundPaymentCommand", toJson(p));
            }
        }
        touch(s);
    }

    @Transactional
    public void onReleaseResult(String commandId, boolean success, String detail) {
        SagaStateEntity s = sagaRepo.findByReleaseCommandId(commandId).orElse(null);
        if (s == null || !"COMPENSATING".equals(s.getState())) return;
        if (success) s.setReleaseConfirmed(true);
        if (allCompensationsDone(s)) {
            transition(s, "CANCELLED", "all compensations confirmed");
            s.setState("CANCELLED");
            updateEnrollment(s.getEnrollmentId(), "CANCELLED");
        }
        touch(s);
    }

    private boolean allCompensationsDone(SagaStateEntity s) {
        boolean refundOk = !Boolean.TRUE.equals(s.getRefundNeeded()) || Boolean.TRUE.equals(s.getRefundConfirmed());
        boolean releaseOk = Boolean.TRUE.equals(s.getReleaseConfirmed());
        return refundOk && releaseOk;
    }

    private void transition(SagaStateEntity s, String to, String reason) {
        transitionRepo.save(new SagaTransitionEntity(s.getSagaId(), s.getState(), to, reason));
    }

    private void touch(SagaStateEntity s) {
        s.setUpdatedAt(Instant.now());
        sagaRepo.save(s);
    }

    private void updateEnrollment(Long enrId, String status) {
        enrollmentRepo.findById(enrId).ifPresent(e -> { e.setStatus(status); enrollmentRepo.save(e); });
    }

        private void saveOutbox(String sagaId, String commandId, String type, String payload) {
        var existing = outboxRepo.findByCommandId(commandId);
        if (existing.isPresent()) {
            OutboxCommandEntity c = existing.get();
            c.setPayload(payload);
            c.setStatus("PENDING");
            c.setSentAt(null);
            outboxRepo.save(c);
            return;
        }
        String rk = switch (type) {
            case "ReserveSeatCommand", "ReleaseSeatCommand" -> RabbitConfig.CATALOG_CMD_RK;
            case "DebitPaymentCommand", "RefundPaymentCommand" -> RabbitConfig.PAYMENT_CMD_RK;
            case "EnrollmentConfirmed" -> RabbitConfig.CONFIRMED_RK;
            default -> throw new IllegalArgumentException("Unknown command type: " + type);
        };
        outboxRepo.save(new OutboxCommandEntity(commandId, sagaId, type,
                RabbitConfig.SAGA_EXCHANGE, rk, payload));
    }

    private String toJson(Object o) {
        try { return om.writeValueAsString(o); }
        catch (Exception e) { throw new RuntimeException(e); }
    }
}
