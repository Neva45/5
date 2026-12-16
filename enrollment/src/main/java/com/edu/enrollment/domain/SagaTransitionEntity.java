package com.edu.enrollment.domain;
import jakarta.persistence.*;
import java.time.Instant;

@Entity @Table(name="saga_transitions")
public class SagaTransitionEntity {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY) private Long id;
    @Column(nullable=false) private String sagaId;
    private String fromState;
    @Column(nullable=false) private String toState;
    private String reason;
    @Column(nullable=false) private Instant createdAt = Instant.now();

    public SagaTransitionEntity() {}
    public SagaTransitionEntity(String saga, String from, String to, String reason) {
        this.sagaId=saga; this.fromState=from; this.toState=to; this.reason=reason;
    }
    public Long getId() { return id; }
    public String getSagaId() { return sagaId; }
    public String getFromState() { return fromState; }
    public String getToState() { return toState; }
    public String getReason() { return reason; }
    public Instant getCreatedAt() { return createdAt; }
}
