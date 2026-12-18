package com.cxshield.backend.review.autoreply;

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

import com.cxshield.backend.common.ApiResponse;
import com.cxshield.backend.review.autoreply.AutoReplyDtos.AutoReplyRuleResponse;
import com.cxshield.backend.review.autoreply.AutoReplyDtos.AutoReplyRunResult;
import com.cxshield.backend.review.autoreply.AutoReplyDtos.AutoReplyTemplateOption;
import com.cxshield.backend.review.autoreply.AutoReplyDtos.SaveAutoReplyRuleRequest;

/**
 * SCRUM-292 (E12.3 / D4-08): API cấu hình và thực thi quy tắc tự động phản hồi đánh giá 5 sao không lời nhắn.
 */
@RestController
@RequestMapping("/api/v1/businesses/{businessId}/auto-reply-rules")
public class AutoReplyController {

	private final AutoReplyService service;

	public AutoReplyController(AutoReplyService service) {
		this.service = service;
	}

	@GetMapping
	public ApiResponse<AutoReplyRuleResponse> getRule(@AuthenticationPrincipal Jwt jwt,
			@PathVariable UUID businessId, @RequestParam(required = false) UUID branchId) {
		return ApiResponse.success(service.getRule(jwt.getTokenValue(), UUID.fromString(jwt.getSubject()),
				businessId, branchId));
	}

	@PutMapping
	public ApiResponse<AutoReplyRuleResponse> saveRule(@AuthenticationPrincipal Jwt jwt,
			@PathVariable UUID businessId, @RequestParam(required = false) UUID branchId,
			@RequestBody(required = false) SaveAutoReplyRuleRequest request) {
		return ApiResponse.success("Đã lưu quy tắc tự động phản hồi 5 sao.",
				service.saveRule(jwt.getTokenValue(), UUID.fromString(jwt.getSubject()), businessId, branchId,
						request));
	}

	@GetMapping("/templates")
	public ApiResponse<List<AutoReplyTemplateOption>> templates(@AuthenticationPrincipal Jwt jwt,
			@PathVariable UUID businessId) {
		return ApiResponse.success(service.listTemplates(jwt.getTokenValue(), UUID.fromString(jwt.getSubject()),
				businessId));
	}

	@PostMapping("/run")
	public ApiResponse<AutoReplyRunResult> run(@AuthenticationPrincipal Jwt jwt,
			@PathVariable UUID businessId, @RequestParam(required = false) UUID branchId,
			@RequestParam(defaultValue = "false") boolean dryRun) {
		return ApiResponse.success(service.processPending(jwt.getTokenValue(), UUID.fromString(jwt.getSubject()),
				businessId, branchId, dryRun));
	}
}
