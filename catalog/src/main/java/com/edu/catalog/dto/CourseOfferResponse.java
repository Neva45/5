package com.edu.catalog.dto;
import java.math.BigDecimal;
public record CourseOfferResponse(Long courseId, String title, BigDecimal price) {}
