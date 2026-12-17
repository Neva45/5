package com.edu.quiz.domain;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "quiz_access")
public class QuizAccessEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private Long enrollmentId;

    @Column(nullable = false)
    private Long userId;

    @Column(nullable = false)
    private Long courseId;

    @Column(nullable = false)
    private String quizName;

    @Column(nullable = false)
    private Integer questionCount;

    @Column(nullable = false)
    private Integer timeLimitMinutes;

    @Column(nullable = false)
    private Integer passingScore;

    @Column(nullable = false)
    private String status; // ACTIVE

    @Column(nullable = false)
    private String actionType; // ACTIVATED_ON_CONFIRMED

    private String sourceEventId;

    @Column(name = "max_attempts", columnDefinition = "integer default 3")
    private Integer maxAttempts = 3;

    @Column(nullable = false)
    private Instant createdAt = Instant.now();

    public QuizAccessEntity() {}

    // Старый конструктор — для обратной совместимости
    public QuizAccessEntity(Long enr, Long uid, Long cid, String name,
                            Integer qn, Integer tl, Integer ps,
                            String status, String action, String src) {
        this(enr, uid, cid, name, qn, tl, ps, status, action, src, 3);
    }

    // Новый конструктор с maxAttempts
    public QuizAccessEntity(Long enr, Long uid, Long cid, String name,
                            Integer qn, Integer tl, Integer ps,
                            String status, String action, String src,
                            Integer maxAttempts) {
        this.enrollmentId = enr;
        this.userId = uid;
        this.courseId = cid;
        this.quizName = name;
        this.questionCount = qn;
        this.timeLimitMinutes = tl;
        this.passingScore = ps;
        this.status = status;
        this.actionType = action;
        this.sourceEventId = src;
        this.maxAttempts = (maxAttempts == null ? 3 : maxAttempts);
    }

    public Long getId() { return id; }
    public Long getEnrollmentId() { return enrollmentId; }
    public Long getUserId() { return userId; }
    public Long getCourseId() { return courseId; }
    public String getQuizName() { return quizName; }
    public Integer getQuestionCount() { return questionCount; }
    public Integer getTimeLimitMinutes() { return timeLimitMinutes; }
    public Integer getPassingScore() { return passingScore; }
    public String getStatus() { return status; }
    public String getActionType() { return actionType; }
    public String getSourceEventId() { return sourceEventId; }
    public Integer getMaxAttempts() { return maxAttempts; }
    public Instant getCreatedAt() { return createdAt; }
}