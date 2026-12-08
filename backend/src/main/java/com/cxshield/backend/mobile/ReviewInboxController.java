package com.cxshield.backend.mobile;

import java.util.List;
import java.util.UUID;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.cxshield.backend.common.ApiResponse;
import com.cxshield.backend.mobile.ReviewInboxService.InboxView;
import com.cxshield.backend.mobile.ReviewInboxService.ReplyRequest;
import com.cxshield.backend.mobile.ReviewInboxService.ReviewView;
import com.cxshield.backend.mobile.ReviewInboxService.TemplateView;

/** E35.1 / M6-02 — hộp thư đánh giá Google (mặt di động của D4-07). */
@RestController
@RequestMapping("/api/v1/reviews")
public class ReviewInboxController {

	private final ReviewInboxService service;

	public ReviewInboxController(ReviewInboxService service) {
		this.service = service;
	}

	@GetMapping
	public ApiResponse<InboxView> list(@AuthenticationPrincipal Jwt jwt,
			@RequestParam(required = false) UUID branchId, @RequestParam(required = false) String status,
			@RequestParam(required = false) Integer limit) {
		return ApiResponse.success(service.list(jwt.getTokenValue(), branchId, status, limit));
	}

	@GetMapping("/templates")
	public ApiResponse<List<TemplateView>> templates(@AuthenticationPrincipal Jwt jwt,
			@RequestParam(required = false) UUID branchId) {
		return ApiResponse.success(service.templates(jwt.getTokenValue(), branchId));
	}

	@PostMapping("/{reviewId}/reply")
	public ApiResponse<ReviewView> reply(@AuthenticationPrincipal Jwt jwt,
			@RequestParam(required = false) UUID branchId, @PathVariable UUID reviewId,
			@RequestBody(required = false) ReplyRequest request) {
		return ApiResponse.success("Đã gửi trả lời.",
				service.reply(jwt.getTokenValue(), UUID.fromString(jwt.getSubject()), branchId, reviewId,
						request == null ? null : request.content()));
	}
}
