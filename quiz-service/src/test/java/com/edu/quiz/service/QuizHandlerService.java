package com.edu.quiz.service;

import com.edu.quiz.domain.InboxMessageEntity;
import com.edu.quiz.domain.QuizAccessEntity;
import com.edu.quiz.repository.InboxMessageRepository;
import com.edu.quiz.repository.QuizAccessRepository;
import jakarta.persistence.EntityManager;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import javax.sql.DataSource;
import java.sql.Connection;
import java.util.UUID;

@Service
public class QuizHandlerService {
    public static final String HANDLER_CONFIRMED = "quiz-confirmed-handler";

    private final InboxMessageRepository inbox;
    private final QuizAccessRepository quiz;
    private final EntityManager em;
    private final boolean isPostgres;

    public QuizHandlerService(InboxMessageRepository i,
                              QuizAccessRepository q,
                              EntityManager e,
                              DataSource ds) {
        inbox = i;
        quiz = q;
        em = e;
        boolean pg = false;
        try (Connection c = ds.getConnection()) {
            pg = c.getMetaData().getDatabaseProductName()
                    .toLowerCase()
                    .contains("postgres");
        } catch (Exception ignored) {}
        this.isPostgres = pg;
    }

    // 9 аргументов — старая сигнатура, делегирует с maxAttempts = 3
    @Transactional
    public boolean activateIdempotently(UUID eventId, String handlerId, Long enrollmentId,
                                        Long userId, Long courseId, String quizName,
                                        Integer qc, Integer tl, Integer ps) {
        return activateIdempotently(eventId, handlerId, enrollmentId, userId, courseId,
                quizName, qc, tl, ps, 3);
    }

    // 10 аргументов — новая сигнатура с maxAttempts
    @Transactional
    public boolean activateIdempotently(UUID eventId, String handlerId, Long enrollmentId,
                                        Long userId, Long courseId, String quizName,
                                        Integer qc, Integer tl, Integer ps,
                                        Integer maxAttempts) {
        if (isPostgres) {
            em.createNativeQuery("SELECT pg_advisory_xact_lock(hashtext(:k))")
              .setParameter("k", eventId + ":" + handlerId)
              .getSingleResult();
        }
        if (inbox.existsByEventIdAndHandlerId(eventId, handlerId)) return false;

        inbox.saveAndFlush(new InboxMessageEntity(eventId, handlerId));
        quiz.saveAndFlush(new QuizAccessEntity(
                enrollmentId, userId, courseId, quizName, qc, tl, ps,
                "ACTIVE", "ACTIVATED_ON_CONFIRMED", eventId.toString(),
                maxAttempts));
        return true;
    }
}