package com.edu.enrollment.client;

import org.springframework.web.bind.annotation.*;
import org.springframework.web.service.annotation.GetExchange;
import org.springframework.web.service.annotation.HttpExchange;
import reactor.core.publisher.Mono;

@HttpExchange("/api/courses")
public interface CatalogClient {
    @GetExchange("/{id}/offer")
    Mono<CourseOffer> getOffer(@PathVariable("id") Long id,
                               @RequestHeader("API-Version") String apiVersion,
                               @RequestHeader("Authorization") String authorization);

    record CourseOffer(Long courseId, String title, java.math.BigDecimal price) {}
}
