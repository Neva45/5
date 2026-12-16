package com.edu.enrollment.repository;
import com.edu.enrollment.domain.SagaStateEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import java.time.Instant;
import java.util.*;

public interface SagaStateRepository extends JpaRepository<SagaStateEntity, String> {
    List<SagaStateEntity> findByStateAndDebitDeadlineBefore(String state, Instant now);
    Optional<SagaStateEntity> findByReserveCommandId(String c);
    Optional<SagaStateEntity> findByDebitCommandId(String c);
    Optional<SagaStateEntity> findByRefundCommandId(String c);
    Optional<SagaStateEntity> findByReleaseCommandId(String c);
}
