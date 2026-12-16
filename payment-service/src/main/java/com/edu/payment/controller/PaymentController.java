package com.edu.payment.controller;
import com.edu.payment.repository.PaymentTransactionRepository;
import com.edu.payment.service.PaymentSagaListener;
import org.springframework.web.bind.annotation.*;
import java.util.*;

@RestController @RequestMapping("/api/payments")
public class PaymentController {
    private final PaymentTransactionRepository repo;
    private final PaymentSagaListener listener;
    public PaymentController(PaymentTransactionRepository r, PaymentSagaListener l) { repo=r; listener=l; }

    @PostMapping("/debug/config")
    public Map<String, Object> configure(@RequestParam(required=false) String mode,
                                         @RequestParam(required=false) Long delayMs,
                                         @RequestParam(required=false) Boolean refundEnabled) {
        listener.configure(mode, delayMs, refundEnabled);
        return stats();
    }
    @PostMapping("/debug/reset-db")
    public Map<String, Object> reset() { repo.deleteAll(); listener.resetAll(); return stats(); }
    @GetMapping("/debug/stats")
    public Map<String, Object> stats() {
        Map<String, Object> m = new LinkedHashMap<>(listener.state());
        m.put("total", repo.count());
        m.put("paid", repo.countByStatus("PAID"));
        m.put("declined", repo.countByStatus("DECLINED"));
        m.put("refunded", repo.countByStatus("REFUNDED"));
        m.put("pending", repo.countByStatus("PENDING"));
        m.put("refundRequested", repo.countByStatus("REFUND_REQUESTED"));
        m.put("transactions", repo.findAll());
        return m;
    }
}
