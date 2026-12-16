package com.edu.quiz.controller;

import com.edu.quiz.dto.QuizOfferResponse;
import com.edu.quiz.messaging.EnrollmentConfirmedListener;
import com.edu.quiz.repository.InboxMessageRepository;
import com.edu.quiz.repository.QuizAccessRepository;
import com.edu.quiz.security.AuthPrincipal;
import com.edu.quiz.security.JwtAuthFilter;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import java.util.*;
import java.util.concurrent.atomic.*;

@RestController @RequestMapping("/api")
public class QuizController {
    private final EnrollmentConfirmedListener listener;
    private final QuizAccessRepository quizRepo;
    private final InboxMessageRepository inboxRepo;
    private final AtomicInteger forcedStatus = new AtomicInteger(0);
    private final AtomicLong forcedDelayMs = new AtomicLong(0);

    public QuizController(EnrollmentConfirmedListener l, QuizAccessRepository q, InboxMessageRepository i) {
        listener=l; quizRepo=q; inboxRepo=i;
    }

    private static final Map<Long, QuizOfferResponse> QUIZZES = Map.of(
        1L, new QuizOfferResponse(1L, "Spring Boot Fundamentals Quiz", 10, 20, 70,
                "10 вопросов по базовым аннотациям, конфигурации и бинам Spring Boot"),
        2L, new QuizOfferResponse(2L, "HighLoad Systems & Linux Quiz", 15, 30, 75,
                "15 вопросов по epoll, памяти и сетевому стеку Linux"),
        3L, new QuizOfferResponse(3L, "Reactive Programming Quiz", 12, 25, 70,
                "12 вопросов по Reactor, backpressure и schedulers")
    );

    @GetMapping("/quizzes/offer")
    public ResponseEntity<?> offer(@RequestParam(defaultValue="1") Long courseId,
                                   @RequestHeader("API-Version") String apiVersion) throws InterruptedException {
        long d = forcedDelayMs.get();
        if (d > 0) Thread.sleep(d);
        int st = forcedStatus.get();
        if (st > 0) return ResponseEntity.status(st).body(Map.of("code", "QUIZ_FORCED_" + st));
        QuizOfferResponse q = QUIZZES.get(courseId);
        if (q == null) return ResponseEntity.status(404).body(Map.of("code", "QUIZ_NOT_FOUND", "courseId", courseId));
        return ResponseEntity.ok(q);
    }

    @GetMapping("/quizzes/access")
    public ResponseEntity<?> listAccess(HttpServletRequest request) {
        AuthPrincipal p = (AuthPrincipal) request.getAttribute(JwtAuthFilter.PRINCIPAL_ATTR);
        if (p == null) return ResponseEntity.status(401).body(Map.of("code", "UNAUTHORIZED"));
        // STUDENT видит только свои доступы; ADMIN/TEACHER видят все.
        var all = quizRepo.findAll();
        var filtered = p.isStudent()
                ? all.stream().filter(q -> Objects.equals(q.getUserId(), p.userId())).toList()
                : all;
        return ResponseEntity.ok(Map.of("access", filtered));
    }

    @PostMapping("/debug/simulation")
    public Map<String, Object> sim(@RequestParam(defaultValue="0") int forcedStatus,
                                   @RequestParam(defaultValue="0") long forcedDelayMs,
                                   @RequestParam(required=false) Boolean crashBeforeAckOnce) {
        this.forcedStatus.set(forcedStatus); this.forcedDelayMs.set(forcedDelayMs);
        listener.configure(crashBeforeAckOnce, false);
        return stats();
    }
    @PostMapping("/debug/reset-db")
    public Map<String, Object> reset() {
        inboxRepo.deleteAll(); quizRepo.deleteAll();
        forcedStatus.set(0); forcedDelayMs.set(0);
        listener.configure(false, true);
        return stats();
    }
    @GetMapping("/debug/stats")
    public Map<String, Object> stats() {
        Map<String, Object> m = new LinkedHashMap<>(listener.counters());
        m.put("totalAccess", quizRepo.count());
        m.put("activatedOnConfirmed", quizRepo.countByActionType("ACTIVATED_ON_CONFIRMED"));
        m.put("access", quizRepo.findAll());
        return m;
    }
}
