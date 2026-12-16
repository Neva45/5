package com.edu.enrollment.service;

import com.edu.enrollment.domain.OutboxCommandEntity;
import com.edu.enrollment.repository.OutboxCommandRepository;
import org.slf4j.Logger; import org.slf4j.LoggerFactory;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageDeliveryMode;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;

@Component
public class OutboxRelay {
    private static final Logger log = LoggerFactory.getLogger(OutboxRelay.class);
    private final OutboxCommandRepository repo;
    private final RabbitTemplate rabbit;
    private final boolean enabled;

    public OutboxRelay(OutboxCommandRepository r, RabbitTemplate rt,
                       @Value("${saga.relay-enabled:true}") boolean enabled) {
        repo=r; rabbit=rt; this.enabled=enabled;
    }

    @Scheduled(fixedDelay = 200)
    public void relay() {
        if (!enabled) return;
        List<OutboxCommandEntity> pending = repo.findByStatusOrderByCreatedAtAsc("PENDING");
        for (OutboxCommandEntity c : pending) {
            try {
                MessageProperties p = new MessageProperties();
                p.setDeliveryMode(MessageDeliveryMode.PERSISTENT);
                p.setContentType(MessageProperties.CONTENT_TYPE_JSON);
                rabbit.send(c.getExchange(), c.getRoutingKey(),
                        new Message(c.getPayload().getBytes(StandardCharsets.UTF_8), p));
                c.setStatus("SENT");
                c.setSentAt(Instant.now());
                repo.save(c);
            } catch (Exception ex) {
                log.warn("Outbox relay failed for {}: {}", c.getCommandId(), ex.getMessage());
            }
        }
    }
}
