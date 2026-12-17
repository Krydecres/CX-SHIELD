package com.cxshield.backend.kpi;

import java.util.UUID;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.cxshield.backend.kpi.KpiService.AnnounceResult;
import com.cxshield.backend.kpi.KpiService.KpiSettings;
import com.cxshield.backend.kpi.KpiService.Leaderboard;

/** D5-05 · KPI nhân viên &amp; bảng đua top ca (E11.2). */
@RestController
@RequestMapping("/api/v1/businesses/{businessId}/branches/{branchId}/kpi")
public class KpiController {

	private final KpiService service;

	public KpiController(KpiService service) {
		this.service = service;
	}

	@GetMapping("/settings")
	public KpiSettings settings(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID businessId,
			@PathVariable UUID branchId, @RequestParam(defaultValue = "SHIFT") String scope) {
		return service.getSettings(jwt.getTokenValue(), userId(jwt), businessId, branchId, scope);
	}

	@PutMapping("/settings")
	public KpiSettings save(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID businessId,
			@PathVariable UUID branchId, @RequestBody KpiSettings request) {
		return service.saveSettings(jwt.getTokenValue(), userId(jwt), businessId, branchId, request);
	}

	@GetMapping("/leaderboard")
	public Leaderboard leaderboard(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID businessId,
			@PathVariable UUID branchId, @RequestParam(defaultValue = "SHIFT") String scope,
			@RequestParam(defaultValue = "WEEK") String period, @RequestParam(defaultValue = "0") int offset) {
		return service.leaderboard(jwt.getTokenValue(), userId(jwt), businessId, branchId, scope, period, offset);
	}

	@PostMapping("/leaderboard/announce")
	public AnnounceResult announce(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID businessId,
			@PathVariable UUID branchId, @RequestParam(defaultValue = "SHIFT") String scope,
			@RequestParam(defaultValue = "WEEK") String period, @RequestParam(defaultValue = "0") int offset) {
		return service.announce(jwt.getTokenValue(), userId(jwt), businessId, branchId, scope, period, offset);
	}

	private static UUID userId(Jwt jwt) {
		return UUID.fromString(jwt.getSubject());
	}

}
