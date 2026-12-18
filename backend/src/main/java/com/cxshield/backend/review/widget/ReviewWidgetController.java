package com.cxshield.backend.review.widget;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;

import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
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
import org.springframework.web.bind.annotation.RestController;

import com.cxshield.backend.common.ApiResponse;
import com.cxshield.backend.review.widget.ReviewWidgetService.WidgetRequest;
import com.cxshield.backend.review.widget.ReviewWidgetService.WidgetView;

@RestController
@RequestMapping("/api/v1")
public class ReviewWidgetController {
	private final ReviewWidgetService service;
	private final ReviewWidgetHtmlRenderer renderer;

	public ReviewWidgetController(ReviewWidgetService service, ReviewWidgetHtmlRenderer renderer) {
		this.service = service;
		this.renderer = renderer;
	}

	@GetMapping("/businesses/{businessId}/review-widgets")
	public ApiResponse<List<WidgetView>> list(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID businessId) {
		return ApiResponse.success(service.list(jwt.getTokenValue(), userId(jwt), businessId));
	}

	@PostMapping("/businesses/{businessId}/review-widgets")
	public ApiResponse<WidgetView> create(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID businessId,
			@RequestBody WidgetRequest request) {
		return ApiResponse.success("Đã tạo widget đánh giá.",
				service.create(jwt.getTokenValue(), userId(jwt), businessId, request));
	}

	@PutMapping("/businesses/{businessId}/review-widgets/{widgetId}")
	public ApiResponse<WidgetView> update(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID businessId,
			@PathVariable UUID widgetId, @RequestBody WidgetRequest request) {
		return ApiResponse.success("Đã cập nhật widget đánh giá.",
				service.update(jwt.getTokenValue(), userId(jwt), businessId, widgetId, request));
	}

	@DeleteMapping("/businesses/{businessId}/review-widgets/{widgetId}")
	public ApiResponse<Void> delete(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID businessId,
			@PathVariable UUID widgetId) {
		service.delete(jwt.getTokenValue(), userId(jwt), businessId, widgetId);
		return ApiResponse.success("Đã xóa widget đánh giá.", null);
	}

	@GetMapping(value = "/public/review-widgets/{token}/embed", produces = MediaType.TEXT_HTML_VALUE)
	public ResponseEntity<String> embed(@PathVariable String token) {
		String html = renderer.render(service.loadEmbed(token));
		return ResponseEntity.ok()
				.contentType(new MediaType("text", "html", StandardCharsets.UTF_8))
				.cacheControl(CacheControl.maxAge(java.time.Duration.ofMinutes(2)).cachePublic())
				.header(HttpHeaders.CONTENT_SECURITY_POLICY,
						"default-src 'none'; style-src 'unsafe-inline'; frame-ancestors *; base-uri 'none'")
				.body(html);
	}

	private static UUID userId(Jwt jwt) {
		return jwt == null || jwt.getSubject() == null ? null : UUID.fromString(jwt.getSubject());
	}
}
