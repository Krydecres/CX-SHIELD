package com.cxshield.backend.audit;

import java.time.OffsetDateTime;
import java.util.UUID;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.cxshield.backend.audit.dto.AuditDtos.AuditLogFilter;
import com.cxshield.backend.audit.dto.AuditDtos.AuditLogPageResponse;

/**
 * API tra cứu và xuất Excel Nhật ký thao tác hệ thống (E24.1 · D5-14).
 */
@RestController
@RequestMapping("/api/v1/businesses/{businessId}/audit-logs")
public class AuditLogController {

	private static final MediaType XLSX_MEDIA_TYPE = MediaType
		.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");

	private final AuditLogService auditLogService;

	public AuditLogController(AuditLogService auditLogService) {
		this.auditLogService = auditLogService;
	}

	@GetMapping
	public AuditLogPageResponse list(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID businessId,
			@RequestParam(required = false) String action, @RequestParam(required = false) String objectType,
			@RequestParam(required = false) UUID branchId, @RequestParam(required = false) UUID actorUserId,
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) OffsetDateTime from,
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) OffsetDateTime to,
			@RequestParam(required = false) String q, @RequestParam(defaultValue = "0") int page,
			@RequestParam(defaultValue = "20") int size) {
		AuditLogFilter filter = new AuditLogFilter(action, objectType, branchId, actorUserId, from, to, q, page, size);
		return auditLogService.listLogs(jwt.getTokenValue(), UUID.fromString(jwt.getSubject()), businessId, filter);
	}

	@GetMapping("/export")
	public ResponseEntity<byte[]> export(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID businessId,
			@RequestParam(required = false) String action, @RequestParam(required = false) String objectType,
			@RequestParam(required = false) UUID branchId, @RequestParam(required = false) UUID actorUserId,
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) OffsetDateTime from,
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) OffsetDateTime to,
			@RequestParam(required = false) String q) {
		AuditLogFilter filter = new AuditLogFilter(action, objectType, branchId, actorUserId, from, to, q, 0,
				AuditLogService.MAX_EXPORT_ROWS);
		byte[] bytes = auditLogService.exportExcel(jwt.getTokenValue(), UUID.fromString(jwt.getSubject()), businessId,
				filter);
		return ResponseEntity.ok()
			.contentType(XLSX_MEDIA_TYPE)
			.header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"audit-logs.xlsx\"")
			.body(bytes);
	}

}
