package com.edu.enrollment.controller;

import com.edu.enrollment.repository.*;
import org.springframework.web.bind.annotation.*;
import java.util.*;

@RestController @RequestMapping("/api/debug")
public class DebugController {
    private final SagaStateRepository sagaRepo;
    private final EnrollmentRepository enrollmentRepo;
    private final OutboxCommandRepository outboxRepo;
    private final SagaTransitionRepository transitionRepo;

    public DebugController(SagaStateRepository s, EnrollmentRepository e,
                           OutboxCommandRepository o, SagaTransitionRepository t) {
        sagaRepo=s; enrollmentRepo=e; outboxRepo=o; transitionRepo=t;
    }

    @GetMapping("/stats")
    public Map<String, Object> stats() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("sagas", sagaRepo.findAll());
        m.put("enrollments", enrollmentRepo.findAll());
        m.put("outboxSize", outboxRepo.count());
        m.put("outboxPending", outboxRepo.findByStatusOrderByCreatedAtAsc("PENDING").size());
        m.put("outboxSent", outboxRepo.findByStatusOrderByCreatedAtAsc("SENT").size());
        m.put("transitions", transitionRepo.count());
        return m;
    }

    @PostMapping("/reset-db")
    public Map<String, Object> reset() {
        transitionRepo.deleteAll(); outboxRepo.deleteAll();
        sagaRepo.deleteAll(); enrollmentRepo.deleteAll();
        return stats();
    }
}
