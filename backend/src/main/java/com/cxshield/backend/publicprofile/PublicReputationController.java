package com.cxshield.backend.publicprofile;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.cxshield.backend.common.ApiResponse;

@RestController
@RequestMapping("/api/v1/public/reputation")
public class PublicReputationController {
    private final PublicReputationService service;
    public PublicReputationController(PublicReputationService service) { this.service = service; }
    @GetMapping("/{slug}")
    public ApiResponse<PublicReputationService.PublicReputationProfile> get(@PathVariable String slug) {
        return ApiResponse.success(service.get(slug));
    }
}
