package com.cxshield.backend.reward;

import java.util.List;
import java.util.UUID;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/v1/businesses/{businessId}/loyalty")
public class LoyaltyController {
    private final LoyaltyService service;
    public LoyaltyController(LoyaltyService service) { this.service = service; }

    @RestController
    @RequestMapping("/api/v1/public/loyalty-card")
    public static class PublicCardController {
        private final LoyaltyCardService cards;
        public PublicCardController(LoyaltyCardService cards) { this.cards = cards; }
        @GetMapping public LoyaltyCardService.CardData load(@RequestParam String token) { return cards.load(token); }
        @PostMapping("/redeem") @ResponseStatus(HttpStatus.CREATED)
        public LoyaltyCardService.RedeemResult redeem(@RequestParam String token, @RequestBody RedeemRequest request) {
            return cards.redeem(token, request.rewardId());
        }
        public record RedeemRequest(UUID rewardId) {}
    }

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

    @GetMapping("/tiers")
    public List<LoyaltyService.Tier> tiers(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID businessId) {
        return service.tiers(jwt.getTokenValue(), businessId);
    }

    @org.springframework.web.bind.annotation.PostMapping("/tiers")
    public LoyaltyService.Tier createTier(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID businessId,
            @Valid @RequestBody LoyaltyService.SaveTierRequest request) {
        return service.saveTier(jwt.getTokenValue(), businessId, null, request);
    }

    @PutMapping("/tiers/{tierId}")
    public LoyaltyService.Tier updateTier(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID businessId,
            @PathVariable UUID tierId, @Valid @RequestBody LoyaltyService.SaveTierRequest request) {
        return service.saveTier(jwt.getTokenValue(), businessId, tierId, request);
    }

    @DeleteMapping("/tiers/{tierId}")
    public void deleteTier(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID businessId,
            @PathVariable UUID tierId) {
        service.deleteTier(jwt.getTokenValue(), businessId, tierId);
    }
}
