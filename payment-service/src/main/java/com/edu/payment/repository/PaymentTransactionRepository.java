package com.edu.payment.repository;
import com.edu.payment.domain.PaymentTransactionEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;

public interface PaymentTransactionRepository extends JpaRepository<PaymentTransactionEntity, String> {
    Optional<PaymentTransactionEntity> findByRefundCommandId(String refundCommandId);
    Optional<PaymentTransactionEntity> findBySagaId(String sagaId);
    long countByStatus(String status);
}
