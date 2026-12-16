package com.edu.quiz.repository;
import com.edu.quiz.domain.InboxMessageEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.UUID;
public interface InboxMessageRepository extends JpaRepository<InboxMessageEntity, Long> {
    boolean existsByEventIdAndHandlerId(UUID eventId, String handlerId);
}
