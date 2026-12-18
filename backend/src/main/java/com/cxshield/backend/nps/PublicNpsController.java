package com.cxshield.backend.nps;

import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.cxshield.backend.nps.NpsDtos.NpsSettingsDto;
import com.cxshield.backend.nps.NpsDtos.SubmitNpsRequest;
import com.cxshield.backend.nps.NpsDtos.SubmitNpsResponse;

/**
 * SCRUM-489 (E34.2 / M6-01): Public API cho khách hàng nộp điểm NPS 0–10 song song điểm sao CSAT 1–5.
 */
@RestController
@RequestMapping("/api/v1/public/nps")
public class PublicNpsController {

	private final NpsService service;

	public PublicNpsController(NpsService service) {
		this.service = service;
	}

	@GetMapping("/{businessId}/config")
	public NpsSettingsDto getConfig(@PathVariable UUID businessId) {
		return service.getPublicConfig(businessId);
	}

	@PostMapping("/{businessId}/submit")
	@ResponseStatus(HttpStatus.CREATED)
	public SubmitNpsResponse submit(
			@PathVariable UUID businessId,
			@RequestBody SubmitNpsRequest request) {
		return service.submitPublicResponse(businessId, request);
	}
}
