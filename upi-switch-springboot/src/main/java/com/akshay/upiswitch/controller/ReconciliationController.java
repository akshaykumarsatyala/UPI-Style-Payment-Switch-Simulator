package com.akshay.upiswitch.controller;

import com.akshay.upiswitch.domain.entity.ReconciliationBreak;
import com.akshay.upiswitch.service.ReconciliationService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/v1/reconciliation")
public class ReconciliationController {
    private final ReconciliationService service;

    public ReconciliationController(ReconciliationService service) {
        this.service = service;
    }

    @PostMapping("/run")
    public ResponseEntity<Map<String, Object>> run(@RequestBody(required = false) Map<String, String> body) {
        String notes = body == null ? null : body.get("notes");
        if (notes != null && notes.length() > 255) {
            throw new IllegalArgumentException("notes must be at most 255 characters");
        }
        return ResponseEntity.ok(service.run(notes));
    }

    @PostMapping("/breaks/{id}/resolve")
    public ReconciliationBreak resolve(@PathVariable Long id) {
        return service.resolve(id);
    }
}
