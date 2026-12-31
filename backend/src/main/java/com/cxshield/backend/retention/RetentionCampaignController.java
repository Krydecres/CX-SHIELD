package com.cxshield.backend.retention;

import java.util.UUID;

import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.cxshield.backend.retention.RetentionCampaignDtos.ExecuteCampaignResponse;
import com.cxshield.backend.retention.RetentionCampaignDtos.RetentionCampaignDto;
import com.cxshield.backend.retention.RetentionCampaignDtos.RetentionCampaignListResponse;
import com.cxshield.backend.retention.RetentionCampaignDtos.UpsertRetentionCampaignRequest;

/**
 * SCRUM-304 (E9.3 / D4-10): REST API quản lý kịch bản chăm sóc khách hàng tự động (Zalo OA / SMS)
 * và xuất file Excel (.xlsx).
 */
@RestController
@RequestMapping("/api/v1/businesses/{businessId}/retention-campaigns")
public class RetentionCampaignController {

	private static final MediaType XLSX_MEDIA_TYPE = MediaType.parseMediaType(
			"application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");

	private final RetentionCampaignService service;

	public RetentionCampaignController(RetentionCampaignService service) {
		this.service = service;
	}

	@GetMapping
	public RetentionCampaignListResponse list(
			@AuthenticationPrincipal Jwt jwt,
			@PathVariable UUID businessId,
			@RequestParam(required = false) UUID branchId) {
		return service.list(jwt.getTokenValue(), UUID.fromString(jwt.getSubject()), businessId, branchId);
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	public RetentionCampaignDto create(
			@AuthenticationPrincipal Jwt jwt,
			@PathVariable UUID businessId,
			@RequestBody UpsertRetentionCampaignRequest request) {
		return service.create(jwt.getTokenValue(), UUID.fromString(jwt.getSubject()), businessId, request);
	}

	@PutMapping("/{campaignId}")
	public RetentionCampaignDto update(
			@AuthenticationPrincipal Jwt jwt,
			@PathVariable UUID businessId,
			@PathVariable UUID campaignId,
			@RequestBody UpsertRetentionCampaignRequest request) {
		return service.update(jwt.getTokenValue(), UUID.fromString(jwt.getSubject()), businessId, campaignId, request);
	}

	@DeleteMapping("/{campaignId}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	public void delete(
			@AuthenticationPrincipal Jwt jwt,
			@PathVariable UUID businessId,
			@PathVariable UUID campaignId) {
		service.delete(jwt.getTokenValue(), UUID.fromString(jwt.getSubject()), businessId, campaignId);
	}

	@PostMapping("/{campaignId}/execute")
	public ExecuteCampaignResponse execute(
			@AuthenticationPrincipal Jwt jwt,
			@PathVariable UUID businessId,
			@PathVariable UUID campaignId,
			@RequestParam(defaultValue = "true") boolean dryRun) {
		return service.execute(jwt.getTokenValue(), UUID.fromString(jwt.getSubject()), businessId, campaignId, dryRun);
	}

	@GetMapping("/export")
	public ResponseEntity<byte[]> exportExcel(
			@AuthenticationPrincipal Jwt jwt,
			@PathVariable UUID businessId,
			@RequestParam(required = false) UUID branchId) {
		byte[] xlsxBytes = service.exportExcel(
				jwt.getTokenValue(), UUID.fromString(jwt.getSubject()), businessId, branchId);
		HttpHeaders headers = new HttpHeaders();
		headers.setContentType(XLSX_MEDIA_TYPE);
		headers.setContentDisposition(ContentDisposition.attachment()
				.filename("retention-campaigns.xlsx")
				.build());
		return ResponseEntity.ok().headers(headers).body(xlsxBytes);
	}
}
