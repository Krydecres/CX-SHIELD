package com.cxshield.backend.complaint;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/public/complaint-tracking")
public class ComplaintTrackingController {
    private final ComplaintTrackingService service;
    public ComplaintTrackingController(ComplaintTrackingService service) { this.service = service; }
    @GetMapping
    public ComplaintTrackingService.TrackingResponse load(@RequestParam String token) {
        return service.load(token);
    }
}
