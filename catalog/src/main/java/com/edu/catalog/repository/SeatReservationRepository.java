package com.edu.catalog.repository;
import com.edu.catalog.domain.SeatReservationEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;

public interface SeatReservationRepository extends JpaRepository<SeatReservationEntity, String> {
    Optional<SeatReservationEntity> findByReleaseCommandId(String releaseCommandId);
    Optional<SeatReservationEntity> findBySagaId(String sagaId);
    long countByStatus(String status);
}
