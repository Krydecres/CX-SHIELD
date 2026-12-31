package com.cxshield.backend.reward;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/public/customer-portal")
public class CustomerPortalController {
    private final CustomerPortalService service;
    public CustomerPortalController(CustomerPortalService service) { this.service = service; }

    @GetMapping
    public CustomerPortalService.PortalData load(@RequestParam String token) { return service.load(token); }
}
