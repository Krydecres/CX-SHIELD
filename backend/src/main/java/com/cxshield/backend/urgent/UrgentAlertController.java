package com.cxshield.backend.urgent;

import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.cxshield.backend.urgent.UrgentAlertService.Delivery;
import com.cxshield.backend.urgent.UrgentAlertService.UrgentAlert;
import com.cxshield.backend.urgent.UrgentAlertService.UrgentSettings;
import com.cxshield.backend.urgent.UrgentAlertService.UrgentSettingsRequest;

/** X4-03 · Cảnh báo khẩn: cuộc gọi / SMS Flash (E26.2). */
@RestController
@RequestMapping("/api/v1/businesses/{businessId}/branches/{branchId}/urgent-alerts")
public class UrgentAlertController {

	private final UrgentAlertService service;

	public UrgentAlertController(UrgentAlertService service) {
		this.service = service;
	}

	public record AcknowledgeRequest(String note) {
	}

	@GetMapping
	public List<UrgentAlert> list(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID businessId,
			@PathVariable UUID branchId, @RequestParam(defaultValue = "false") boolean openOnly,
			@RequestParam(defaultValue = "7") int days) {
		return service.list(jwt.getTokenValue(), userId(jwt), businessId, branchId, openOnly, days);
	}

	@PostMapping("/{feedbackId}/acknowledge")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	public void acknowledge(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID businessId,
			@PathVariable UUID branchId, @PathVariable UUID feedbackId,
			@RequestBody(required = false) AcknowledgeRequest request) {
		service.acknowledge(jwt.getTokenValue(), userId(jwt), businessId, branchId, feedbackId,
				request == null ? null : request.note());
	}

	@GetMapping("/settings")
	public UrgentSettings settings(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID businessId,
			@PathVariable UUID branchId) {
		return service.getSettings(jwt.getTokenValue(), userId(jwt), businessId, branchId);
	}

	@PutMapping("/settings")
	public UrgentSettings save(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID businessId,
			@PathVariable UUID branchId, @RequestBody UrgentSettingsRequest request) {
		return service.saveSettings(jwt.getTokenValue(), userId(jwt), businessId, branchId,
				request == null ? null : request.toSettings());
	}

	@PostMapping("/settings/test")
	public List<Delivery> test(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID businessId,
			@PathVariable UUID branchId) {
		return service.test(jwt.getTokenValue(), userId(jwt), businessId, branchId);
	}

	private static UUID userId(Jwt jwt) {
		return UUID.fromString(jwt.getSubject());
	}

}
