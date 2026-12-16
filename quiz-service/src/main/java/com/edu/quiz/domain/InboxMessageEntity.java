package com.edu.quiz.domain;
import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity @Table(name="inbox_messages",
    uniqueConstraints = @UniqueConstraint(name="uk_inbox", columnNames={"event_id","handler_id"}))
public class InboxMessageEntity {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY) private Long id;
    @Column(name="event_id", nullable=false) private UUID eventId;
    @Column(name="handler_id", nullable=false, length=100) private String handlerId;
    @Column(nullable=false) private Instant processedAt = Instant.now();

    public InboxMessageEntity() {}
    public InboxMessageEntity(UUID e, String h) { this.eventId=e; this.handlerId=h; }
    public Long getId() { return id; }
    public UUID getEventId() { return eventId; }
    public String getHandlerId() { return handlerId; }
    public Instant getProcessedAt() { return processedAt; }
}
