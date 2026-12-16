package com.edu.enrollment.controller;

import com.edu.enrollment.client.CatalogClient;
import com.edu.enrollment.client.QuizClient;
import com.edu.enrollment.domain.*;
import com.edu.enrollment.repository.*;
import com.edu.enrollment.security.AuthPrincipal;
import com.edu.enrollment.security.JwtAuthFilter;
import com.edu.enrollment.service.SagaOrchestrator;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger; import org.slf4j.LoggerFactory;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import reactor.core.publisher.Mono;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.*;

@RestController @RequestMapping("/api")
public class EnrollmentController {
    private static final Logger log = LoggerFactory.getLogger(EnrollmentController.class);

    private final EnrollmentRepository enrollmentRepo;
    private final SagaStateRepository sagaRepo;
    private final SagaTransitionRepository transitionRepo;
    private final SagaOrchestrator orchestrator;
    private final CatalogClient catalogClient;
    private final QuizClient quizClient;

    public EnrollmentController(EnrollmentRepository e, SagaStateRepository s,
                                SagaTransitionRepository t, SagaOrchestrator o,
                                CatalogClient cc, QuizClient qc) {
        enrollmentRepo=e; sagaRepo=s; transitionRepo=t; orchestrator=o;
        catalogClient=cc; quizClient=qc;
    }

    public record PaidEnrollmentRequest(Long courseId, BigDecimal amount) {}

    /**
     * POST /api/enrollments/paid — старт Saga.
     * STUDENT создаёт запись только для себя (userId берётся из JWT).
     */
    @PostMapping("/enrollments/paid")
    public ResponseEntity<?> paid(@RequestBody PaidEnrollmentRequest req, HttpServletRequest request) {
        AuthPrincipal p = (AuthPrincipal) request.getAttribute(JwtAuthFilter.PRINCIPAL_ATTR);
        if (p == null) return ResponseEntity.status(401).body(Map.of("code", "UNAUTHORIZED"));
        if (!p.isStudent() && !p.isAdmin())
            return ResponseEntity.status(403).body(Map.of("code", "FORBIDDEN_STUDENT_ONLY"));
        if (req.courseId() == null || req.amount() == null)
            return ResponseEntity.status(400).body(Map.of("code", "BAD_REQUEST"));

        Map<String, Object> result = orchestrator.createPaid(p.userId(), req.courseId(), req.amount());
        return ResponseEntity.status(201).body(result);
    }

    /**
     * GET /api/enrollments/{id} — версионированный ответ.
     * 1.0: enrollmentId, userId, courseId, status, type, amount, createdAt
     * 2.0: + courseOffer (catalog) + quizAvailable + quizParameters (quiz-service)
     * Таймаут: не более 1 сек на всё (0.5с catalog + 0.4с quiz).
     */
    @GetMapping("/enrollments/{id}")
    public ResponseEntity<?> get(@PathVariable Long id,
                                 @RequestHeader("API-Version") String apiVersion,
                                 HttpServletRequest request) {
        AuthPrincipal p = (AuthPrincipal) request.getAttribute(JwtAuthFilter.PRINCIPAL_ATTR);
        if (p == null) return ResponseEntity.status(401).body(Map.of("code", "UNAUTHORIZED"));

        EnrollmentEntity e = enrollmentRepo.findById(id).orElse(null);
        if (e == null) return ResponseEntity.status(404).body(Map.of("code", "ENROLLMENT_NOT_FOUND"));

        if (p.isStudent() && !Objects.equals(e.getUserId(), p.userId()))
            return ResponseEntity.status(403).body(Map.of("code", "FORBIDDEN_NOT_OWNER"));

        Map<String, Object> v1 = v1Payload(e);
        if ("1.0".equals(apiVersion)) return ResponseEntity.ok(v1);

        String authHeader = request.getHeader("Authorization");

        Mono<CatalogClient.CourseOffer> offerMono = catalogClient
                .getOffer(e.getCourseId(), apiVersion, authHeader)
                .timeout(Duration.ofMillis(900));

        Mono<QuizClient.QuizOffer> quizMono = quizClient
                .getOffer(e.getCourseId(), apiVersion, authHeader)
                .timeout(Duration.ofMillis(900))
                .onErrorResume(ex -> {
                    log.warn("Quiz service unavailable for enrollment {}: {}", id, ex.getMessage());
                    return Mono.empty();
                });

        CatalogClient.CourseOffer offer;
        Optional<QuizClient.QuizOffer> quizOpt;
        try {
            reactor.util.function.Tuple2<CatalogClient.CourseOffer, Optional<QuizClient.QuizOffer>> tuple =
                    Mono.zip(offerMono, quizMono.map(Optional::of).defaultIfEmpty(Optional.empty()))
                            .block(Duration.ofMillis(950));
            offer = tuple.getT1();
            quizOpt = tuple.getT2();
        } catch (Exception ex) {
            log.warn("Catalog unavailable for enrollment {}: {}", id, ex.getMessage());
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                    .body(Map.of("code", "CATALOG_UNAVAILABLE",
                            "message", "Catalog service is unavailable"));
        }

        Map<String, Object> v2 = new LinkedHashMap<>(v1);
        v2.put("courseOffer", offer);

        boolean quizAvailable = "CONFIRMED".equals(e.getStatus()) && quizOpt.isPresent();
        Map<String, Object> quizData = quizOpt.map(q -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("courseId", q.courseId());
            m.put("quizName", q.quizName());
            m.put("questionCount", q.questionCount());
            m.put("timeLimitMinutes", q.timeLimitMinutes());
            m.put("passingScore", q.passingScore());
            m.put("description", q.description());
            return m;
        }).orElse(null);

        v2.put("quizAvailable", quizAvailable);
        v2.put("quizParameters", quizData);
        return ResponseEntity.ok(v2);
    }

    @GetMapping("/enrollments")
    public ResponseEntity<?> list(HttpServletRequest request) {
        AuthPrincipal p = (AuthPrincipal) request.getAttribute(JwtAuthFilter.PRINCIPAL_ATTR);
        if (p == null) return ResponseEntity.status(401).body(Map.of("code", "UNAUTHORIZED"));
        var all = enrollmentRepo.findAll();
        var list = p.isStudent()
                ? all.stream().filter(e -> Objects.equals(e.getUserId(), p.userId())).toList()
                : all;
        return ResponseEntity.ok(Map.of("enrollments", list));
    }

    @GetMapping("/sagas/{sagaId}")
    public ResponseEntity<?> saga(@PathVariable String sagaId, HttpServletRequest request) {
        AuthPrincipal p = (AuthPrincipal) request.getAttribute(JwtAuthFilter.PRINCIPAL_ATTR);
        if (p == null) return ResponseEntity.status(401).body(Map.of("code", "UNAUTHORIZED"));
        var s = sagaRepo.findById(sagaId).orElse(null);
        if (s == null) return ResponseEntity.status(404).body(Map.of("code", "SAGA_NOT_FOUND"));
        if (p.isStudent() && !Objects.equals(s.getUserId(), p.userId()))
            return ResponseEntity.status(403).body(Map.of("code", "FORBIDDEN_NOT_OWNER"));
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("sagaId", s.getSagaId()); m.put("enrollmentId", s.getEnrollmentId());
        m.put("state", s.getState()); m.put("userId", s.getUserId());
        m.put("courseId", s.getCourseId()); m.put("amount", s.getAmount());
        m.put("reserveCommandId", s.getReserveCommandId());
        m.put("debitCommandId", s.getDebitCommandId());
        m.put("refundCommandId", s.getRefundCommandId());
        m.put("releaseCommandId", s.getReleaseCommandId());
        m.put("reserveConfirmed", s.getReserveConfirmed());
        m.put("debitConfirmed", s.getDebitConfirmed());
        m.put("refundConfirmed", s.getRefundConfirmed());
        m.put("releaseConfirmed", s.getReleaseConfirmed());
        m.put("refundNeeded", s.getRefundNeeded());
        m.put("compensationAttempts", s.getCompensationAttempts());
        m.put("transitions", transitionRepo.findBySagaIdOrderByCreatedAtAsc(sagaId));
        return ResponseEntity.ok(m);
    }

    private Map<String, Object> v1Payload(EnrollmentEntity e) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("enrollmentId", e.getId());
        m.put("userId", e.getUserId());
        m.put("courseId", e.getCourseId());
        m.put("status", e.getStatus());
        m.put("type", e.getType());
        m.put("amount", e.getAmount());
        m.put("createdAt", e.getCreatedAt());
        return m;
    }
}
