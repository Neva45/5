package com.edu.enrollment.repository;
import com.edu.enrollment.domain.OutboxCommandEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface OutboxCommandRepository extends JpaRepository<OutboxCommandEntity, Long> {
    List<OutboxCommandEntity> findByStatusOrderByCreatedAtAsc(String status);
    boolean existsByCommandId(String commandId);
    Optional<OutboxCommandEntity> findByCommandId(String commandId);
}