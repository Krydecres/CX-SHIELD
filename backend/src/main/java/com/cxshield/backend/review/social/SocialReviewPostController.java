package com.cxshield.backend.review.social;

import java.util.List;
import java.util.UUID;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.cxshield.backend.common.ApiResponse;
import com.cxshield.backend.mobile.ReviewInboxRepository.ReviewRow;

@RestController
@RequestMapping("/api/v1/social-review-posts")
public class SocialReviewPostController {
    private final SocialReviewPostService service;
    public SocialReviewPostController(SocialReviewPostService service) { this.service = service; }
    @GetMapping public ApiResponse<List<SocialReviewPostRepository.PostRow>> list(@AuthenticationPrincipal Jwt jwt, @RequestParam UUID branchId) {
        return ApiResponse.success(service.list(jwt.getTokenValue(), branchId));
    }
    @GetMapping("/reviews") public ApiResponse<List<ReviewRow>> reviews(@AuthenticationPrincipal Jwt jwt, @RequestParam UUID branchId) {
        return ApiResponse.success(service.fiveStarReviews(jwt.getTokenValue(), branchId));
    }
    @PostMapping public ApiResponse<SocialReviewPostRepository.PostRow> create(@AuthenticationPrincipal Jwt jwt, @RequestParam UUID branchId, @RequestBody SocialReviewPostService.CreateRequest request) {
        return ApiResponse.success("Đã tạo ảnh trích dẫn đánh giá.", service.create(jwt.getTokenValue(), UUID.fromString(jwt.getSubject()), branchId, request));
    }
    @DeleteMapping("/{id}") public ApiResponse<Void> delete(@AuthenticationPrincipal Jwt jwt, @RequestParam UUID branchId, @PathVariable UUID id) {
        service.delete(jwt.getTokenValue(), branchId, id);
        return ApiResponse.success("Đã xóa ảnh.", null);
    }
}
