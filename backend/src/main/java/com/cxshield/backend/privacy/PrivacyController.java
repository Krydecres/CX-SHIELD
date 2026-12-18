package com.cxshield.backend.privacy;

import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import com.cxshield.backend.privacy.PrivacyDtos.*;
import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/v1/businesses/{businessId}/privacy")
public class PrivacyController {
    private final PrivacyService service;
    public PrivacyController(PrivacyService service) { this.service=service; }
    @GetMapping("/settings") public Settings settings(@AuthenticationPrincipal Jwt jwt,@PathVariable UUID businessId) { return service.settings(jwt.getTokenValue(),uid(jwt),businessId); }
    @PutMapping("/settings") public Settings saveSettings(@AuthenticationPrincipal Jwt jwt,@PathVariable UUID businessId,@RequestBody Settings body) { return service.saveSettings(jwt.getTokenValue(),uid(jwt),businessId,body); }
    @GetMapping("/policies") public List<Policy> policies(@AuthenticationPrincipal Jwt jwt,@PathVariable UUID businessId) { return service.policies(jwt.getTokenValue(),uid(jwt),businessId); }
    @PutMapping("/policies") public Policy savePolicy(@AuthenticationPrincipal Jwt jwt,@PathVariable UUID businessId,@RequestBody UpsertPolicy body) { return service.savePolicy(jwt.getTokenValue(),uid(jwt),businessId,body); }
    @GetMapping("/requests") public List<SubjectRequest> requests(@AuthenticationPrincipal Jwt jwt,@PathVariable UUID businessId) { return service.requests(jwt.getTokenValue(),uid(jwt),businessId); }
    @GetMapping("/customers") public List<CustomerOption> customers(@AuthenticationPrincipal Jwt jwt,@PathVariable UUID businessId) { return service.customers(jwt.getTokenValue(),uid(jwt),businessId); }
    @PostMapping("/requests") @ResponseStatus(HttpStatus.CREATED) public SubjectRequest createRequest(@AuthenticationPrincipal Jwt jwt,@PathVariable UUID businessId,@RequestBody CreateRequest body) { return service.createRequest(jwt.getTokenValue(),uid(jwt),businessId,body); }
    @PutMapping("/requests/{id}") public SubjectRequest updateRequest(@AuthenticationPrincipal Jwt jwt,@PathVariable UUID businessId,@PathVariable UUID id,@RequestBody UpdateRequestStatus body) { return service.updateRequest(jwt.getTokenValue(),uid(jwt),businessId,id,body); }
    @GetMapping("/retention/preview") public RunPreview preview(@AuthenticationPrincipal Jwt jwt,@PathVariable UUID businessId) { return service.preview(jwt.getTokenValue(),uid(jwt),businessId); }
    private static UUID uid(Jwt jwt) { return UUID.fromString(jwt.getSubject()); }
}
