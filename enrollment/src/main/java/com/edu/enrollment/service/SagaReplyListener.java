package com.edu.enrollment.service;

import com.edu.enrollment.config.RabbitConfig;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.rabbitmq.client.Channel;
import org.slf4j.Logger; import org.slf4j.LoggerFactory;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;

@Service
public class SagaReplyListener {
    private static final Logger log = LoggerFactory.getLogger(SagaReplyListener.class);
    private final SagaOrchestrator orch;
    private final ObjectMapper om;

    public SagaReplyListener(SagaOrchestrator o, ObjectMapper m) { orch=o; om=m; }

    @RabbitListener(queues = RabbitConfig.REPLIES_QUEUE)
    public void onReply(Message msg, Channel ch) throws Exception {
        long tag = msg.getMessageProperties().getDeliveryTag();
        try {
            JsonNode n = om.readTree(new String(msg.getBody(), StandardCharsets.UTF_8));
            String type = n.path("replyType").asText();
            String cmdId = n.path("commandId").asText();
            boolean ok = n.path("success").asBoolean();
            String detail = n.path("detail").asText("");

            switch (type) {
                case "SeatReservedReply", "SeatReservationFailedReply" -> orch.onSeatReserved(cmdId, ok, detail);
                case "PaymentSucceededReply", "PaymentDeclinedReply" -> orch.onPaymentResult(cmdId, ok, detail);
                case "PaymentRefundedReply", "PaymentRefundFailedReply" -> orch.onRefundResult(cmdId, ok, detail);
                case "SeatReleasedReply" -> orch.onReleaseResult(cmdId, ok, detail);
                default -> log.warn("Unknown reply type: {}", type);
            }
            ch.basicAck(tag, false);
        } catch (Exception ex) {
            log.error("Saga reply listener failed: {}", ex.getMessage());
            ch.basicNack(tag, false, false);
        }
    }
}
