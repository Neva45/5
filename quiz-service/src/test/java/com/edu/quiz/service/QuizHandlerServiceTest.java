package com.edu.quiz.service;

import com.edu.quiz.repository.InboxMessageRepository;
import com.edu.quiz.repository.QuizAccessRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(properties = {
        "spring.autoconfigure.exclude=org.springframework.boot.autoconfigure.amqp.RabbitAutoConfiguration",
        "spring.datasource.url=jdbc:h2:mem:quiztest;DB_CLOSE_DELAY=-1;MODE=PostgreSQL",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.H2Dialect"
})
class QuizHandlerServiceTest {

    @Autowired QuizHandlerService handler;
    @Autowired QuizAccessRepository quizRepo;
    @Autowired InboxMessageRepository inboxRepo;

    @Test
    void repeatedEvent_createsSingleAccessRecord() {
        UUID eventId = UUID.randomUUID();
        long enr = 101L, uid = 201L, cid = 301L;

        boolean first = handler.activateIdempotently(
                eventId, QuizHandlerService.HANDLER_CONFIRMED,
                enr, uid, cid, "Test Quiz", 10, 20, 70);
        boolean second = handler.activateIdempotently(
                eventId, QuizHandlerService.HANDLER_CONFIRMED,
                enr, uid, cid, "Test Quiz", 10, 20, 70);

        assertTrue(first, "первая доставка должна обработаться");
        assertFalse(second, "повторная доставка должна быть отброшена inbox");

        long accessCount = quizRepo.findAll().stream()
                .filter(a -> eventId.toString().equals(a.getSourceEventId()))
                .count();
        assertEquals(1, accessCount, "на одно событие — одна запись доступа (вариант 5)");

        assertTrue(inboxRepo.existsByEventIdAndHandlerId(eventId, QuizHandlerService.HANDLER_CONFIRMED),
                "в inbox должна быть одна запись на eventId");
    }
}