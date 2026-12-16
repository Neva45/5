package com.edu.enrollment.repository;
import com.edu.enrollment.domain.SagaTransitionEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
public interface SagaTransitionRepository extends JpaRepository<SagaTransitionEntity, Long> {
    List<SagaTransitionEntity> findBySagaIdOrderByCreatedAtAsc(String sagaId);
}
