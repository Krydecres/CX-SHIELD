package com.cxshield.backend.ai;

import java.util.List;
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

import com.cxshield.backend.ai.DigestService.Digest;
import com.cxshield.backend.ai.DigestService.DigestSettings;
import com.cxshield.backend.ai.DigestService.SendResult;

/** D5-04 · Bản tin AI định kỳ (E11.3). Chỉ Chủ cơ sở. */
@RestController
@RequestMapping("/api/v1/businesses/{businessId}/ai/digests")
public class DigestController {

	private final DigestService service;

	public DigestController(DigestService service) {
		this.service = service;
	}

	@GetMapping
	public List<Digest> list(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID businessId) {
		return service.list(jwt.getTokenValue(), userId(jwt), businessId);
	}

	@PostMapping
	public SendResult generate(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID businessId,
			@RequestParam(defaultValue = "false") boolean send) {
		return service.generateNow(jwt.getTokenValue(), userId(jwt), businessId, send);
	}

	@PostMapping("/{digestId}/send")
	public SendResult send(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID businessId,
			@PathVariable UUID digestId) {
		return service.send(jwt.getTokenValue(), userId(jwt), businessId, digestId);
	}

	@GetMapping("/settings")
	public DigestSettings settings(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID businessId) {
		return service.getSettings(jwt.getTokenValue(), userId(jwt), businessId);
	}

	@PutMapping("/settings")
	public DigestSettings save(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID businessId,
			@RequestBody DigestSettings request) {
		return service.saveSettings(jwt.getTokenValue(), userId(jwt), businessId, request);
	}

	private static UUID userId(Jwt jwt) {
		return UUID.fromString(jwt.getSubject());
	}

}
