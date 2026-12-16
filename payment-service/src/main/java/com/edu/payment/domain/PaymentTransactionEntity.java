package com.edu.payment.domain;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;

@Entity @Table(name="payment_transactions")
public class PaymentTransactionEntity {
    @Id @Column(length=64) private String debitCommandId;
    @Column(length=64, unique=true) private String refundCommandId;
    @Column(nullable=false, length=64) private String sagaId;
    @Column(nullable=false) private Long userId;
    @Column(nullable=false, precision=12, scale=2) private BigDecimal amount;
    @Column(nullable=false) private String status; // PENDING, PAID, DECLINED, REFUND_REQUESTED, REFUNDED
    @Column(nullable=false) private Instant createdAt;
    private Instant refundedAt;

    public PaymentTransactionEntity() {}
    public PaymentTransactionEntity(String cmd, String sagaId, Long uid, BigDecimal amt, String status) {
        this.debitCommandId=cmd; this.sagaId=sagaId; this.userId=uid; this.amount=amt;
        this.status=status; this.createdAt=Instant.now();
    }
    public String getDebitCommandId() { return debitCommandId; }
    public String getRefundCommandId() { return refundCommandId; } public void setRefundCommandId(String r) { this.refundCommandId=r; }
    public String getSagaId() { return sagaId; }
    public Long getUserId() { return userId; }
    public BigDecimal getAmount() { return amount; }
    public String getStatus() { return status; } public void setStatus(String s) { this.status=s; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getRefundedAt() { return refundedAt; } public void setRefundedAt(Instant i) { this.refundedAt=i; }
}
