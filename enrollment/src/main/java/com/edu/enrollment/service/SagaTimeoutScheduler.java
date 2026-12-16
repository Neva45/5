package com.edu.enrollment.service;

import com.edu.enrollment.domain.SagaStateEntity;
import com.edu.enrollment.repository.SagaStateRepository;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.List;

@Component
public class SagaTimeoutScheduler {
    private final SagaStateRepository repo;
    private final SagaOrchestrator orch;

    public SagaTimeoutScheduler(SagaStateRepository r, SagaOrchestrator o) { repo=r; orch=o; }

    @Scheduled(fixedDelay = 500)
    public void checkTimeouts() {
        List<SagaStateEntity> expired =
                repo.findByStateAndDebitDeadlineBefore("DEBITING", Instant.now());
        for (SagaStateEntity s : expired) {
            orch.onDebitTimeout(s.getSagaId());
        }
    }
}
