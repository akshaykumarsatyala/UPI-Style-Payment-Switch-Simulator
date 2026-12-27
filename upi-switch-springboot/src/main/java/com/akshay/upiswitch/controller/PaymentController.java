package com.akshay.upiswitch.controller;

import com.akshay.upiswitch.domain.entity.PaymentTransaction;
import com.akshay.upiswitch.dto.PaymentInitiateRequest;
import com.akshay.upiswitch.dto.PaymentResponse;
import com.akshay.upiswitch.dto.ReverseRequest;
import com.akshay.upiswitch.service.PaymentSwitchService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/payments")
public class PaymentController {
    private final PaymentSwitchService service;

    public PaymentController(PaymentSwitchService service) {
        this.service = service;
    }

    @PostMapping("/initiate")
    public ResponseEntity<PaymentResponse> initiate(@Valid @RequestBody PaymentInitiateRequest req) {
        return ResponseEntity.status(HttpStatus.ACCEPTED).body(service.initiate(req));
    }

    @GetMapping
    public List<PaymentTransaction> list(@RequestParam(required = false) String status,
                                         @RequestParam(defaultValue = "50") int limit) {
        return service.list(status, limit);
    }

    @GetMapping("/{utr}")
    public Map<String, Object> detail(@PathVariable String utr) {
        return service.detail(utr);
    }

    @PostMapping("/{utr}/reverse")
    public ResponseEntity<Map<String, Object>> reverse(@PathVariable String utr,
                                                       @Valid @RequestBody ReverseRequest req) {
        return ResponseEntity.accepted().body(service.requestReversal(utr, req));
    }
}
