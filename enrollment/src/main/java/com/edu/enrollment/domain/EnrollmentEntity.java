package com.edu.enrollment.domain;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;

@Entity @Table(name="enrollments")
public class EnrollmentEntity {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY) private Long id;
    @Column(nullable=false) private Long userId;
    @Column(nullable=false) private Long courseId;
    @Column(nullable=false) private String status; // CONFIRMED, CANCELLED, MANUAL_REVIEW, PENDING_PAYMENT
    @Column(nullable=false) private String type;   // FREE, PAID
    @Column(precision=12, scale=2) private BigDecimal amount;
    @Column(nullable=false) private Instant createdAt = Instant.now();
    private String sagaId;

    public EnrollmentEntity() {}
    public EnrollmentEntity(Long uid, Long cid, String status, String type, BigDecimal amt, String sagaId) {
        this.userId=uid; this.courseId=cid; this.status=status; this.type=type;
        this.amount=amt; this.sagaId=sagaId;
    }
    public Long getId() { return id; }
    public Long getUserId() { return userId; } public Long getCourseId() { return courseId; }
    public String getStatus() { return status; } public void setStatus(String s) { this.status=s; }
    public String getType() { return type; } public BigDecimal getAmount() { return amount; }
    public Instant getCreatedAt() { return createdAt; }
    public String getSagaId() { return sagaId; }
}
