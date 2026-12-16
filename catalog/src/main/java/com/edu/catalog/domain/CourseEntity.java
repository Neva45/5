package com.edu.catalog.domain;
import jakarta.persistence.*;
import java.math.BigDecimal;

@Entity @Table(name="courses")
public class CourseEntity {
    @Id private Long courseId;
    @Column(nullable=false) private String title;
    @Column(nullable=false, precision=12, scale=2) private BigDecimal price;
    @Column(nullable=false) private Integer availableSeats;
    @Column(nullable=false) private Long teacherId;

    public CourseEntity() {}
    public CourseEntity(Long id, String t, BigDecimal p, Integer seats, Long tid) {
        this.courseId=id; this.title=t; this.price=p; this.availableSeats=seats; this.teacherId=tid;
    }
    public Long getCourseId() { return courseId; }
    public String getTitle() { return title; } public void setTitle(String t) { this.title=t; }
    public BigDecimal getPrice() { return price; } public void setPrice(BigDecimal p) { this.price=p; }
    public Integer getAvailableSeats() { return availableSeats; } public void setAvailableSeats(Integer s) { this.availableSeats=s; }
    public Long getTeacherId() { return teacherId; } public void setTeacherId(Long t) { this.teacherId=t; }
}
