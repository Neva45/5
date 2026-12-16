package com.edu.enrollment.domain;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;

@Entity @Table(name="saga_states")
public class SagaStateEntity {
    @Id @Column(length=64) private String sagaId;
    private Long enrollmentId;
    @Column(nullable=false) private Long userId;
    @Column(nullable=false) private Long courseId;
    @Column(precision=12, scale=2) private BigDecimal amount;
    @Column(nullable=false, length=32) private String state;
    private String reserveCommandId;
    private String debitCommandId;
    private String refundCommandId;
    private String releaseCommandId;
    private Boolean reserveConfirmed;
    private Boolean debitConfirmed;
    private Boolean refundConfirmed;
    private Boolean releaseConfirmed;
    private Boolean refundNeeded;
    @Column(nullable=false) private Integer compensationAttempts = 0;
    private Integer debitReplyAttempts = 0;
    @Column(nullable=false) private Instant createdAt = Instant.now();
    @Column(nullable=false) private Instant updatedAt = Instant.now();
    private Instant debitDeadline;

    public SagaStateEntity() {}
    public SagaStateEntity(String id, Long enr, Long uid, Long cid, BigDecimal amt) {
        this.sagaId=id; this.enrollmentId=enr; this.userId=uid; this.courseId=cid; this.amount=amt;
        this.state="NEW";
    }
    public String getSagaId() { return sagaId; }
    public Long getEnrollmentId() { return enrollmentId; } public void setEnrollmentId(Long v) { this.enrollmentId=v; }
    public Long getUserId() { return userId; } public Long getCourseId() { return courseId; }
    public BigDecimal getAmount() { return amount; }
    public String getState() { return state; } public void setState(String v) { this.state=v; }
    public String getReserveCommandId() { return reserveCommandId; } public void setReserveCommandId(String v) { this.reserveCommandId=v; }
    public String getDebitCommandId() { return debitCommandId; } public void setDebitCommandId(String v) { this.debitCommandId=v; }
    public String getRefundCommandId() { return refundCommandId; } public void setRefundCommandId(String v) { this.refundCommandId=v; }
    public String getReleaseCommandId() { return releaseCommandId; } public void setReleaseCommandId(String v) { this.releaseCommandId=v; }
    public Boolean getReserveConfirmed() { return reserveConfirmed; } public void setReserveConfirmed(Boolean v) { this.reserveConfirmed=v; }
    public Boolean getDebitConfirmed() { return debitConfirmed; } public void setDebitConfirmed(Boolean v) { this.debitConfirmed=v; }
    public Boolean getRefundConfirmed() { return refundConfirmed; } public void setRefundConfirmed(Boolean v) { this.refundConfirmed=v; }
    public Boolean getReleaseConfirmed() { return releaseConfirmed; } public void setReleaseConfirmed(Boolean v) { this.releaseConfirmed=v; }
    public Boolean getRefundNeeded() { return refundNeeded; } public void setRefundNeeded(Boolean v) { this.refundNeeded=v; }
    public Integer getCompensationAttempts() { return compensationAttempts; } public void setCompensationAttempts(Integer v) { this.compensationAttempts=v; }
    public Integer getDebitReplyAttempts() { return debitReplyAttempts; } public void setDebitReplyAttempts(Integer v) { this.debitReplyAttempts=v; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; } public void setUpdatedAt(Instant v) { this.updatedAt=v; }
    public Instant getDebitDeadline() { return debitDeadline; } public void setDebitDeadline(Instant v) { this.debitDeadline=v; }
}
