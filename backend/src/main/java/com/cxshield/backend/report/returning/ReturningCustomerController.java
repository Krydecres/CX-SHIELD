package com.cxshield.backend.report.returning;

import java.util.UUID;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.cxshield.backend.common.ApiResponse;
import com.cxshield.backend.report.returning.ReturningCustomerDtos.ReturningCustomerReportResponse;

/**
 * SCRUM-293 (E31.2 / D5-06): API báo cáo tỷ lệ khách hàng từng chê quay lại cơ sở.
 */
@RestController
@RequestMapping("/api/v1/businesses/{businessId}/reports")
public class ReturningCustomerController {

	private final ReturningCustomerService service;

	public ReturningCustomerController(ReturningCustomerService service) {
		this.service = service;
	}

	@GetMapping("/returning-detractors")
	public ApiResponse<ReturningCustomerReportResponse> report(
			@AuthenticationPrincipal Jwt jwt,
			@PathVariable UUID businessId,
			@RequestParam(required = false) UUID branchId,
			@RequestParam(required = false) Integer days) {
		return ApiResponse.success(service.getReport(jwt.getTokenValue(), UUID.fromString(jwt.getSubject()),
				businessId, branchId, days));
	}
}
