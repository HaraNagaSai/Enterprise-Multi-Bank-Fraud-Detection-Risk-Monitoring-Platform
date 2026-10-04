package com.bank.frauddetection.controller;

import com.bank.frauddetection.dto.rules.RulePolicyRequest;
import com.bank.frauddetection.dto.rules.RulePolicyResponse;
import com.bank.frauddetection.service.RulePolicyService;
import jakarta.validation.Valid;
import java.security.Principal;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/**
 * Gap 4 — Rule Policy REST API.
 * Allows bank admins to view and override rule score deltas per bank.
 * Platform admins manage global defaults.
 *
 * GET  /api/rules/policies                → list effective policies for caller's bank
 * GET  /api/rules/policies/defaults       → list platform-wide defaults
 * POST /api/rules/policies                → create bank-specific override
 * PUT  /api/rules/policies/{id}           → update policy
 * DELETE /api/rules/policies/{id}         → delete bank-specific policy
 */
@RestController
@RequestMapping("/api/rules/policies")
public class RulePolicyController {

    private final RulePolicyService rulePolicyService;

    public RulePolicyController(RulePolicyService rulePolicyService) {
        this.rulePolicyService = rulePolicyService;
    }

    @GetMapping
    public List<RulePolicyResponse> listEffective(
            @RequestParam(required = false) Long bankId,
            Principal principal) {
        return rulePolicyService.listForBank(bankId);
    }

    @GetMapping("/defaults")
    public List<RulePolicyResponse> listDefaults() {
        return rulePolicyService.listDefaults();
    }

    @PostMapping
    public ResponseEntity<RulePolicyResponse> create(
            @RequestParam(required = false) Long bankId,
            @Valid @RequestBody RulePolicyRequest req,
            Principal principal) {
        RulePolicyResponse created = rulePolicyService.create(bankId, req, principal.getName());
        return ResponseEntity.status(201).body(created);
    }

    @PutMapping("/{id}")
    public RulePolicyResponse update(
            @PathVariable Long id,
            @Valid @RequestBody RulePolicyRequest req,
            Principal principal) {
        return rulePolicyService.update(id, req, principal.getName());
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable Long id, Principal principal) {
        rulePolicyService.delete(id, principal.getName());
        return ResponseEntity.noContent().build();
    }
}
