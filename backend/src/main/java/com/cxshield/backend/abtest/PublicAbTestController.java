package com.cxshield.backend.abtest;

import java.util.UUID;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.cxshield.backend.abtest.AbTestDtos.AbTestVariantDto;
import com.cxshield.backend.abtest.AbTestDtos.AssignVariantResponse;

/**
 * SCRUM-490 (E34.3): Public API phân luồng A/B khách quét QR và ghi nhận chuyển đổi hoàn thành khảo sát / bấm sang Google.
 */
@RestController
@RequestMapping("/api/v1/public/ab-tests")
public class PublicAbTestController {

	private final AbTestService service;

	public PublicAbTestController(AbTestService service) {
		this.service = service;
	}

	@PostMapping("/{businessId}/assign")
	public ResponseEntity<AssignVariantResponse> assign(
			@PathVariable UUID businessId,
			@RequestParam(required = false) String visitorKey,
			@RequestParam(required = false) UUID branchId) {
		return service.assignPublicVariant(businessId, branchId, visitorKey)
				.map(ResponseEntity::ok)
				.orElseGet(() -> ResponseEntity.noContent().build());
	}

	@PostMapping("/variants/{variantId}/event")
	public AbTestVariantDto recordEvent(
			@PathVariable UUID variantId,
			@RequestParam String eventType) {
		return service.recordPublicEvent(variantId, eventType);
	}
}
