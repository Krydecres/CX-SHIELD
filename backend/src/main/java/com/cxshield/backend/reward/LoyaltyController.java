package com.cxshield.backend.reward;

import java.util.List;
import java.util.UUID;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/v1/businesses/{businessId}/loyalty")
public class LoyaltyController {
    private final LoyaltyService service;
    public LoyaltyController(LoyaltyService service) { this.service = service; }

    @GetMapping("/rules")
    public List<LoyaltyService.Rule> rules(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID businessId) {
        return service.rules(jwt.getTokenValue(), businessId);
    }

    @PutMapping("/rules/{triggerType}")
    public LoyaltyService.Rule saveRule(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID businessId,
            @PathVariable String triggerType, @Valid @RequestBody LoyaltyService.SaveRuleRequest request) {
        return service.saveRule(jwt.getTokenValue(), businessId, triggerType, request);
    }

    @GetMapping("/customers/{customerId}")
    public LoyaltyService.CustomerLedger ledger(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID businessId,
            @PathVariable UUID customerId) {
        return service.ledger(jwt.getTokenValue(), businessId, customerId);
    }
}
