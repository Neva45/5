package com.edu.enrollment.repository;
import com.edu.enrollment.domain.EnrollmentEntity;
import org.springframework.data.jpa.repository.JpaRepository;
public interface EnrollmentRepository extends JpaRepository<EnrollmentEntity, Long> {}
