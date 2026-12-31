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

import com.cxshield.backend.report.dto.ShiftReportDtos.ShiftReportResponse;

/** D5-09 · Báo cáo doanh thu &amp; đánh giá theo ca / thu ngân (E10.3). */
@RestController
public class ShiftReportController {

	private final ShiftReportService service;

	public ShiftReportController(ShiftReportService service) {
		this.service = service;
	}

	@GetMapping("/api/v1/businesses/{businessId}/branches/{branchId}/shift-report")
	public ShiftReportResponse report(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID businessId,
			@PathVariable UUID branchId,
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
		return service.report(jwt.getTokenValue(), UUID.fromString(jwt.getSubject()), businessId, branchId, from, to);
	}

}
