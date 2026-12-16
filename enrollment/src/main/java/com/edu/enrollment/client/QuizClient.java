package com.edu.enrollment.client;

import org.springframework.web.bind.annotation.*;
import org.springframework.web.service.annotation.GetExchange;
import org.springframework.web.service.annotation.HttpExchange;
import reactor.core.publisher.Mono;

@HttpExchange("/api/quizzes")
public interface QuizClient {
    @GetExchange("/offer")
    Mono<QuizOffer> getOffer(@RequestParam("courseId") Long courseId,
                             @RequestHeader("API-Version") String apiVersion,
                             @RequestHeader("Authorization") String authorization);
                             
    record QuizOffer(Long courseId, String quizName, Integer questionCount,
                     Integer timeLimitMinutes, Integer passingScore, String description) {}
}
