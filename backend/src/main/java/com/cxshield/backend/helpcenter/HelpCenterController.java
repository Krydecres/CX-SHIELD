package com.cxshield.backend.helpcenter;

import java.util.List;
import java.util.UUID;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.cxshield.backend.common.ApiResponse;
import com.cxshield.backend.helpcenter.HelpArticleRepository.HelpArticleRow;

/** SCRUM-469 / E33.1 — D6-04 Trung tâm Trợ giúp & Kho Tri thức. */
@RestController
public class HelpCenterController {

	private final HelpCenterService service;

	public HelpCenterController(HelpCenterService service) {
		this.service = service;
	}

	@GetMapping("/api/v1/public/help/articles")
	public ApiResponse<List<HelpArticleRow>> search(@RequestParam(required = false) String query,
			@RequestParam(required = false) String category, @RequestParam(required = false) String industry,
			@RequestParam(required = false) String screenCode) {
		return ApiResponse.success(service.search(query, category, industry, screenCode));
	}

	@GetMapping("/api/v1/public/help/articles/{slug}")
	public ApiResponse<HelpArticleRow> getArticle(@PathVariable String slug) {
		return ApiResponse.success(service.getArticle(slug));
	}

	@GetMapping("/api/v1/public/help/categories")
	public ApiResponse<List<String>> categories() {
		return ApiResponse.success(service.listCategories());
	}

	@GetMapping("/api/v1/help/articles")
	public ApiResponse<List<HelpArticleRow>> listAll(@AuthenticationPrincipal Jwt jwt) {
		service.requireAdmin(jwt);
		return ApiResponse.success(service.listAllForAdmin());
	}

	@PostMapping("/api/v1/help/articles")
	public ApiResponse<HelpArticleRow> create(@AuthenticationPrincipal Jwt jwt,
			@RequestBody CreateArticleRequest request) {
		service.requireAdmin(jwt);
		return ApiResponse.success("Đã tạo bài viết.",
				service.create(request.title(), request.category(), request.bodyMarkdown(), request.content(),
						request.industry(), request.screenCode(), request.published(),
						request.videoUrl(), request.videoTitle()));
	}

	@PutMapping("/api/v1/help/articles/{id}")
	public ApiResponse<HelpArticleRow> update(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id,
			@RequestBody CreateArticleRequest request) {
		service.requireAdmin(jwt);
		return ApiResponse.success("Đã cập nhật bài viết.",
				service.update(id, request.title(), request.category(), request.bodyMarkdown(), request.content(),
						request.published(), request.industry(), request.screenCode(),
						request.videoUrl(), request.videoTitle()));
	}

	public record CreateArticleRequest(String title, String category, String bodyMarkdown, String content,
			String industry, String screenCode, boolean published, String videoUrl, String videoTitle) {
	}
}
