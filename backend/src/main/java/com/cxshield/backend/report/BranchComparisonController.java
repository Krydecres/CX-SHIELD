package com.cxshield.backend.report;

import java.time.LocalDate;
import java.util.UUID;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.cxshield.backend.report.dto.BranchComparisonDtos.BranchComparisonResponse;

/** D5-02 · So sánh chi nhánh (E3.2). */
@RestController
public class BranchComparisonController {

	private final BranchComparisonService service;

	public BranchComparisonController(BranchComparisonService service) {
		this.service = service;
	}

	@GetMapping("/api/v1/businesses/{businessId}/branch-comparison")
	public BranchComparisonResponse compare(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID businessId,
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
		return service.compare(jwt.getTokenValue(), businessId, from, to);
	}

}
