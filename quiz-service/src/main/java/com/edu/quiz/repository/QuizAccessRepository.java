package com.edu.quiz.repository;
import com.edu.quiz.domain.QuizAccessEntity;
import org.springframework.data.jpa.repository.JpaRepository;
public interface QuizAccessRepository extends JpaRepository<QuizAccessEntity, Long> {
    long countByActionType(String actionType);
}
