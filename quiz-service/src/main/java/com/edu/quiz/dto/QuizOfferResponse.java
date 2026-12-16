package com.edu.quiz.dto;
public record QuizOfferResponse(Long courseId, String quizName, Integer questionCount,
                                Integer timeLimitMinutes, Integer passingScore, String description) {}
