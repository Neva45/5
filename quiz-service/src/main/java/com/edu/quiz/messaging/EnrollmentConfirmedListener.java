package com.edu.quiz.messaging;

import com.edu.quiz.config.RabbitTopologyConfig;
import com.edu.quiz.service.QuizHandlerService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.rabbitmq.client.Channel;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

@Component
public class EnrollmentConfirmedListener {
    private static final Logger log = LoggerFactory.getLogger(EnrollmentConfirmedListener.class);

    private final QuizHandlerService handler;
    private final ObjectMapper om;

    private final AtomicBoolean crashBeforeAckOnce = new AtomicBoolean(false);
    private final AtomicInteger deliveries = new AtomicInteger(0);
    private final AtomicInteger duplicates = new AtomicInteger(0);

    public EnrollmentConfirmedListener(QuizHandlerService h, ObjectMapper m) {
        this.handler = h;
        this.om = m;
    }

    public void configure(Boolean crashOnce, boolean resetCounters) {
        if (crashOnce != null) crashBeforeAckOnce.set(crashOnce);
        if (resetCounters) {
            deliveries.set(0);
            duplicates.set(0);
        }
    }

    public Map<String, Object> counters() {
        return Map.of(
                "deliveries", deliveries.get(),
                "duplicates", duplicates.get(),
                "crashBeforeAckOnce", crashBeforeAckOnce.get()
        );
    }

    @RabbitListener(queues = RabbitTopologyConfig.CONFIRMED_QUEUE)
    public void onConfirmed(Message msg, Channel ch) throws Exception {
        long tag = msg.getMessageProperties().getDeliveryTag();
        deliveries.incrementAndGet();
        try {
            JsonNode r = om.readTree(new String(msg.getBody(), StandardCharsets.UTF_8));

            String eventId = r.path("eventId").asText("");
            long enr = r.path("enrollmentId").asLong(-1);
            long cid = r.path("courseId").asLong(-1);
            long uid = r.path("userId").asLong(-1);
            String quizName = r.path("quizName").asText("Course Quiz");
            int qc = r.path("questionCount").asInt(10);
            int tl = r.path("timeLimitMinutes").asInt(20);
            int ps = r.path("passingScore").asInt(70);
            int maxAttempts = r.path("maxAttempts").asInt(3);

            if (eventId.isBlank() || enr <= 0 || cid <= 0 || uid <= 0) {
                ch.basicReject(tag, false);
                return;
            }

            boolean ok = handler.activateIdempotently(
                    UUID.fromString(eventId),
                    QuizHandlerService.HANDLER_CONFIRMED,
                    enr, uid, cid, quizName, qc, tl, ps, maxAttempts);

            if (!ok) duplicates.incrementAndGet();

            if (crashBeforeAckOnce.compareAndSet(true, false)) {
                log.warn("Task 12: redelivering eventId={} before ACK", eventId);
                ch.basicNack(tag, false, true);
                return;
            }
            ch.basicAck(tag, false);
        } catch (Exception ex) {
            log.error("Quiz listener failed: {}", ex.getMessage());
            ch.basicReject(tag, false);
        }
    }
}