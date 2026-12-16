package com.edu.catalog.service;
import com.edu.catalog.domain.CourseEntity;
import com.edu.catalog.repository.CourseRepository;
import com.edu.catalog.repository.SeatReservationRepository;
import jakarta.annotation.PostConstruct;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.math.BigDecimal;

@Service
public class CatalogSeedService {
    private final CourseRepository courseRepository;
    private final SeatReservationRepository reservationRepository;
    public CatalogSeedService(CourseRepository c, SeatReservationRepository r) { courseRepository=c; reservationRepository=r; }

    @PostConstruct public void init() { if (courseRepository.count() == 0) seedDefaults(); }

    @Transactional public void resetAll() { reservationRepository.deleteAll(); courseRepository.deleteAll(); seedDefaults(); }

    @Transactional public void seedDefaults() {
        courseRepository.save(new CourseEntity(1L, "Spring Boot Microservices",      new BigDecimal("12000.00"), 10, 201L));
        courseRepository.save(new CourseEntity(2L, "HighLoad Systems & Linux",       new BigDecimal("18500.00"), 10, 202L));
        courseRepository.save(new CourseEntity(3L, "Reactive Programming in Java",   new BigDecimal("15000.00"), 10, 201L));
        courseRepository.save(new CourseEntity(4L, "Sold Out Course",                 new BigDecimal("9900.00"),  0, 202L));
    }
}
