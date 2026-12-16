package com.edu.catalog.service;

import com.edu.catalog.config.RabbitConfig;
import com.edu.catalog.domain.CourseEntity;
import com.edu.catalog.domain.SeatReservationEntity;
import com.edu.catalog.repository.CourseRepository;
import com.edu.catalog.repository.SeatReservationRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.rabbitmq.client.Channel;
import org.springframework.amqp.core.*;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;

@Service
public class CatalogSagaListener {
    private final CourseRepository courseRepository;
    private final SeatReservationRepository reservationRepository;
    private final RabbitTemplate rabbitTemplate;
    private final ObjectMapper objectMapper;
    private final TransactionTemplate txTemplate;

    private final AtomicInteger reserveProcessed = new AtomicInteger(0);
    private final AtomicInteger releaseProcessed = new AtomicInteger(0);
    private final AtomicInteger duplicatesIgnored = new AtomicInteger(0);

    public CatalogSagaListener(CourseRepository c, SeatReservationRepository r, RabbitTemplate rt,
                               ObjectMapper om, PlatformTransactionManager tm) {
        this.courseRepository=c; this.reservationRepository=r; this.rabbitTemplate=rt;
        this.objectMapper=om; this.txTemplate=new TransactionTemplate(tm);
    }

    public void resetCounters() { reserveProcessed.set(0); releaseProcessed.set(0); duplicatesIgnored.set(0); }
    public Map<String, Object> counters() {
        return Map.of("reserveProcessed", reserveProcessed.get(),
                "releaseProcessed", releaseProcessed.get(),
                "duplicatesIgnored", duplicatesIgnored.get());
    }

    @RabbitListener(queues = RabbitConfig.COMMANDS_QUEUE)
    public void onCommand(Message msg, Channel channel) throws Exception {
        long tag = msg.getMessageProperties().getDeliveryTag();
        try {
            JsonNode node = objectMapper.readTree(new String(msg.getBody(), StandardCharsets.UTF_8));
            String type = node.path("commandType").asText();
            String cmdId = node.path("commandId").asText();
            String sagaId = node.path("sagaId").asText();
            Map<String, Object> reply;
            if ("ReserveSeatCommand".equals(type)) {
                reply = handleReserve(cmdId, sagaId, node.path("courseId").asLong(), node.path("userId").asLong());
            } else if ("ReleaseSeatCommand".equals(type)) {
                reply = handleRelease(cmdId, node.path("originalReserveCommandId").asText(""), sagaId);
            } else { channel.basicAck(tag, false); return; }
            publishReply(reply);
            channel.basicAck(tag, false);
        } catch (Exception ex) {
            channel.basicNack(tag, false, false);
        }
    }

    private Map<String, Object> handleReserve(String cmdId, String sagaId, long cid, long uid) {
        return txTemplate.execute(status -> {
            Optional<SeatReservationEntity> existing = reservationRepository.findById(cmdId);
            if (existing.isPresent()) {
                duplicatesIgnored.incrementAndGet();
                SeatReservationEntity res = existing.get();
                boolean ok = !"FAILED".equals(res.getStatus());
                Map<String, Object> r = reply(ok ? "SeatReservedReply" : "SeatReservationFailedReply",
                        cmdId, sagaId, ok, ok ? "idempotent replay: RESERVED" : "idempotent replay: no seats");
                courseRepository.findById(cid).ifPresent(c -> r.put("price", c.getPrice()));
                return r;
            }
            Optional<CourseEntity> opt = courseRepository.findByIdForUpdate(cid);
            if (opt.isEmpty() || opt.get().getAvailableSeats() <= 0) {
                reservationRepository.save(new SeatReservationEntity(cmdId, sagaId, cid, uid, "FAILED"));
                reserveProcessed.incrementAndGet();
                return reply("SeatReservationFailedReply", cmdId, sagaId, false, "No available seats");
            }
            CourseEntity course = opt.get();
            course.setAvailableSeats(course.getAvailableSeats() - 1);
            courseRepository.save(course);
            reservationRepository.save(new SeatReservationEntity(cmdId, sagaId, cid, uid, "RESERVED"));
            reserveProcessed.incrementAndGet();
            Map<String, Object> r = reply("SeatReservedReply", cmdId, sagaId, true, "Seat reserved");
            r.put("price", course.getPrice());
            r.put("remainingSeats", course.getAvailableSeats());
            return r;
        });
    }

    private Map<String, Object> handleRelease(String releaseCmdId, String origReserveCmdId, String sagaId) {
        return txTemplate.execute(status -> {
            if (reservationRepository.findByReleaseCommandId(releaseCmdId).isPresent()) {
                duplicatesIgnored.incrementAndGet();
                return reply("SeatReleasedReply", releaseCmdId, sagaId, true, "idempotent replay: already released");
            }
            Optional<SeatReservationEntity> opt = !origReserveCmdId.isBlank()
                    ? reservationRepository.findById(origReserveCmdId)
                    : reservationRepository.findBySagaId(sagaId);
            if (opt.isEmpty()) {
                // Явно возвращаем false — важно для отладки «refund был, а reserve не было».
                return reply("SeatReleasedReply", releaseCmdId, sagaId, false, "Reservation not found");
            }
            SeatReservationEntity res = opt.get();
            if ("RESERVED".equals(res.getStatus())) {
                courseRepository.findByIdForUpdate(res.getCourseId()).ifPresent(c -> {
                    c.setAvailableSeats(c.getAvailableSeats() + 1);
                    courseRepository.save(c);
                });
                res.setStatus("RELEASED");
                res.setReleaseCommandId(releaseCmdId);
                res.setReleasedAt(Instant.now());
                reservationRepository.save(res);
                releaseProcessed.incrementAndGet();
            } else if ("RELEASED".equals(res.getStatus())) {
                duplicatesIgnored.incrementAndGet();
            }
            return reply("SeatReleasedReply", releaseCmdId, sagaId, true, "Seat released");
        });
    }

    private Map<String, Object> reply(String type, String cmdId, String sagaId, boolean ok, String detail) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("replyType", type); m.put("commandId", cmdId); m.put("sagaId", sagaId);
        m.put("success", ok); m.put("detail", detail); m.put("timestamp", Instant.now().toString());
        return m;
    }

    private void publishReply(Map<String, Object> reply) throws Exception {
        MessageProperties props = new MessageProperties();
        props.setDeliveryMode(MessageDeliveryMode.PERSISTENT);
        props.setContentType(MessageProperties.CONTENT_TYPE_JSON);
        rabbitTemplate.send(RabbitConfig.SAGA_EXCHANGE, RabbitConfig.REPLIES_RK,
                new Message(objectMapper.writeValueAsBytes(reply), props));
    }
}
