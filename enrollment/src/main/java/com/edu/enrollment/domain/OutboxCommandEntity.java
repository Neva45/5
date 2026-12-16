package com.edu.enrollment.domain;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "outbox_commands")
public class OutboxCommandEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 64)
    private String commandId;

    @Column(nullable = false)
    private String sagaId;

    @Column(nullable = false)
    private String commandType;

    @Column(nullable = false)
    private String exchange;

    @Column(nullable = false)
    private String routingKey;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String payload;

    @Column(nullable = false)
    private String status = "PENDING";

    @Column(nullable = false)
    private Instant createdAt = Instant.now();

    private Instant sentAt;

    public OutboxCommandEntity() {}

    public OutboxCommandEntity(String cmdId, String sagaId, String type,
                               String exchange, String rk, String payload) {
        this.commandId = cmdId;
        this.sagaId = sagaId;
        this.commandType = type;
        this.exchange = exchange;
        this.routingKey = rk;
        this.payload = payload;
    }

    public Long getId() { return id; }
    public String getCommandId() { return commandId; }
    public String getSagaId() { return sagaId; }
    public String getCommandType() { return commandType; }
    public String getExchange() { return exchange; }
    public String getRoutingKey() { return routingKey; }
    public String getPayload() { return payload; }
    public void setPayload(String payload) { this.payload = payload; }   // ← добавлено
    public String getStatus() { return status; }
    public void setStatus(String s) { this.status = s; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getSentAt() { return sentAt; }
    public void setSentAt(Instant i) { this.sentAt = i; }
}