package com.edu.catalog.repository;
import com.edu.catalog.domain.CourseEntity;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import java.util.Optional;

public interface CourseRepository extends JpaRepository<CourseEntity, Long> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT c FROM CourseEntity c WHERE c.courseId = :id")
    Optional<CourseEntity> findByIdForUpdate(@Param("id") Long id);
}
