package com.edu.catalog.controller;

import com.edu.catalog.domain.CourseEntity;
import com.edu.catalog.dto.CourseOfferResponse;
import com.edu.catalog.repository.CourseRepository;
import com.edu.catalog.repository.SeatReservationRepository;
import com.edu.catalog.security.AuthPrincipal;
import com.edu.catalog.security.JwtAuthFilter;
import com.edu.catalog.service.CatalogSagaListener;
import com.edu.catalog.service.CatalogSeedService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.*;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import java.math.BigDecimal;
import java.util.*;
import java.util.concurrent.atomic.*;

@RestController @RequestMapping("/api")
public class CatalogController {
    private final CourseRepository courseRepository;
    private final SeatReservationRepository reservationRepository;
    private final CatalogSeedService seedService;
    private final CatalogSagaListener listener;
    private final AtomicInteger forcedStatus = new AtomicInteger(0);
    private final AtomicInteger failFirstN = new AtomicInteger(0);
    private final AtomicLong forcedDelayMs = new AtomicLong(0);
    private final AtomicInteger requestCounter = new AtomicInteger(0);
    private final AtomicReference<String> lastVersion = new AtomicReference<>("");

    public CatalogController(CourseRepository c, SeatReservationRepository r,
                             CatalogSeedService s, CatalogSagaListener l) {
        courseRepository=c; reservationRepository=r; seedService=s; listener=l;
    }

    public record UpdateCourseRequest(String title, BigDecimal price, Integer availableSeats) {}
    public record CreateCourseRequest(Long courseId, String title, BigDecimal price, Integer availableSeats, Long teacherId) {}

    @GetMapping("/courses/{id}/offer")
    public ResponseEntity<?> offer(@PathVariable Long id,
                                   @RequestHeader("API-Version") String apiVersion) throws InterruptedException {
        lastVersion.set(apiVersion);
        int attempt = requestCounter.incrementAndGet();
        long d = forcedDelayMs.get();
        if (d > 0) Thread.sleep(d);
        if (failFirstN.get() > 0 && attempt <= failFirstN.get()) {
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                    .header("X-Catalog-Version", apiVersion)
                    .body(Map.of("code", "SIMULATED_503"));
        }
        int st = forcedStatus.get();
        if (st > 0) {
            return ResponseEntity.status(st).header("X-Catalog-Version", apiVersion)
                    .body(Map.of("code", "CATALOG_FORCED_" + st));
        }
        CourseEntity c = courseRepository.findById(id).orElse(null);
        if (c == null) return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("code", "COURSE_NOT_FOUND"));
        return ResponseEntity.ok().header("X-Catalog-Version", apiVersion)
                .body(new CourseOfferResponse(c.getCourseId(), c.getTitle(), c.getPrice()));
    }

    @GetMapping("/courses/{id}")
    public ResponseEntity<?> get(@PathVariable Long id, @RequestHeader("API-Version") String v) {
        lastVersion.set(v);
        return courseRepository.findById(id)
                .<ResponseEntity<?>>map(c -> {
                    Map<String,Object> m = new LinkedHashMap<>();
                    m.put("courseId", c.getCourseId()); m.put("title", c.getTitle());
                    m.put("price", c.getPrice()); m.put("availableSeats", c.getAvailableSeats());
                    m.put("teacherId", c.getTeacherId());
                    return ResponseEntity.ok().header("X-Catalog-Version", v).body(m);
                })
                .orElseGet(() -> ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("code", "COURSE_NOT_FOUND")));
    }

    @PutMapping("/courses/{id}")
    @Transactional
    public ResponseEntity<?> update(@PathVariable Long id, @RequestBody UpdateCourseRequest req,
                                    HttpServletRequest request) {
        AuthPrincipal p = (AuthPrincipal) request.getAttribute(JwtAuthFilter.PRINCIPAL_ATTR);
        if (p == null) return ResponseEntity.status(401).body(Map.of("code", "UNAUTHORIZED"));
        CourseEntity course = courseRepository.findById(id).orElse(null);
        if (course == null) return ResponseEntity.status(404).body(Map.of("code", "COURSE_NOT_FOUND"));

        if (p.isAdmin()) { /* any */ }
        else if (p.isTeacher()) {
            if (!Objects.equals(course.getTeacherId(), p.userId()))
                return ResponseEntity.status(403).body(Map.of("code", "FORBIDDEN_NOT_OWNER"));
        } else {
            return ResponseEntity.status(403).body(Map.of("code", "FORBIDDEN_ROLE"));
        }
        if (req.title() != null && !req.title().isBlank()) course.setTitle(req.title());
        if (req.price() != null) course.setPrice(req.price());
        if (req.availableSeats() != null) course.setAvailableSeats(req.availableSeats());
        courseRepository.save(course);
        return ResponseEntity.ok(Map.of("courseId", course.getCourseId(), "title", course.getTitle(),
                "price", course.getPrice(), "availableSeats", course.getAvailableSeats(),
                "updatedBy", p.userId(), "updatedByRole", p.role()));
    }

    @PostMapping("/courses")
    @Transactional
    public ResponseEntity<?> create(@RequestBody CreateCourseRequest req, HttpServletRequest request) {
        AuthPrincipal p = (AuthPrincipal) request.getAttribute(JwtAuthFilter.PRINCIPAL_ATTR);
        if (p == null) return ResponseEntity.status(401).body(Map.of("code", "UNAUTHORIZED"));
        if (!p.isAdmin()) return ResponseEntity.status(403).body(Map.of("code", "FORBIDDEN_ADMIN_ONLY"));
        CourseEntity c = courseRepository.save(new CourseEntity(req.courseId(), req.title(),
                req.price() != null ? req.price() : new BigDecimal("10000.00"),
                req.availableSeats() != null ? req.availableSeats() : 10,
                req.teacherId() != null ? req.teacherId() : 201L));
        return ResponseEntity.status(201).body(c);
    }

    @PostMapping("/simulation/config")
    public Map<String, Object> sim(@RequestParam(defaultValue="0") int forcedStatus,
                                   @RequestParam(defaultValue="0") int failFirstN,
                                   @RequestParam(defaultValue="0") long forcedDelayMs) {
        this.forcedStatus.set(forcedStatus); this.failFirstN.set(failFirstN);
        this.forcedDelayMs.set(forcedDelayMs); this.requestCounter.set(0);
        return stats();
    }

    @GetMapping("/simulation/stats")
    public Map<String, Object> stats() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("requestCount", requestCounter.get());
        m.put("forcedStatus", forcedStatus.get());
        m.put("failFirstN", failFirstN.get());
        m.put("forcedDelayMs", forcedDelayMs.get());
        m.put("lastReceivedApiVersion", lastVersion.get());
        return m;
    }

    @PostMapping("/debug/reset-db")
    public Map<String, Object> resetDb() {
        forcedStatus.set(0); failFirstN.set(0); forcedDelayMs.set(0);
        requestCounter.set(0); lastVersion.set("");
        listener.resetCounters(); seedService.resetAll();
        return debug();
    }

    @GetMapping("/debug/stats")
    public Map<String, Object> debug() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("courses", courseRepository.findAll());
        m.put("reserved", reservationRepository.countByStatus("RESERVED"));
        m.put("released", reservationRepository.countByStatus("RELEASED"));
        m.put("failed",   reservationRepository.countByStatus("FAILED"));
        m.putAll(listener.counters());
        return m;
    }
}
