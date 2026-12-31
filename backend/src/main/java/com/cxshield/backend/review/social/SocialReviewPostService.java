package com.cxshield.backend.review.social;

import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;

import com.cxshield.backend.account.AccountRepository;
import com.cxshield.backend.account.AccountRepository.BranchRow;
import com.cxshield.backend.common.ApiException;
import com.cxshield.backend.mobile.ReviewInboxRepository;

@Service
public class SocialReviewPostService {
    private final AccountRepository accounts;
    private final ReviewInboxRepository reviews;
    private final SocialReviewPostRepository posts;
    public SocialReviewPostService(AccountRepository accounts, ReviewInboxRepository reviews, SocialReviewPostRepository posts) {
        this.accounts = accounts; this.reviews = reviews; this.posts = posts;
    }

    public List<SocialReviewPostRepository.PostRow> list(String token, UUID branchId) {
        requireBranch(token, branchId);
        return posts.find(branchId);
    }

    public List<ReviewInboxRepository.ReviewRow> fiveStarReviews(String token, UUID branchId) {
        requireBranch(token, branchId);
        return reviews.findByBranch(branchId, null, 100).stream()
                .filter(r -> r.rating() != null && r.rating() == 5).toList();
    }

    public SocialReviewPostRepository.PostRow create(String token, UUID userId, UUID branchId, CreateRequest request) {
        BranchRow branch = requireBranch(token, branchId);
        boolean member = accounts.findActiveMemberships(token, userId).stream()
                .anyMatch(m -> branch.businessId().equals(m.businessId()) && List.of("OWNER", "BRANCH_MANAGER", "CS_STAFF").contains(m.roleName()));
        if (!member) throw ApiException.forbidden("Bạn không có quyền tạo nội dung cho cơ sở này.");
        if (request == null || request.reviewId() == null) throw ApiException.badRequest("REVIEW_REQUIRED", "Vui lòng chọn đánh giá 5 sao.");
        var review = reviews.findById(branchId, request.reviewId())
                .filter(r -> r.rating() != null && r.rating() == 5)
                .orElseThrow(() -> ApiException.badRequest("FIVE_STAR_REVIEW_REQUIRED", "Chỉ có thể tạo ảnh từ đánh giá 5 sao thuộc chi nhánh này."));
        String format = request.format() == null ? "SQUARE" : request.format().trim().toUpperCase();
        if (!List.of("SQUARE", "STORY").contains(format)) throw ApiException.badRequest("INVALID_FORMAT", "Tỷ lệ ảnh phải là SQUARE hoặc STORY.");
        String template = request.template() == null ? "CLASSIC" : request.template().trim().toUpperCase();
        if (!List.of("CLASSIC", "DARK", "MINIMAL").contains(template)) throw ApiException.badRequest("INVALID_TEMPLATE", "Mẫu ảnh không hợp lệ.");
        String quote = request.quote() == null ? review.content() : request.quote().trim();
        if (quote == null || quote.isBlank()) quote = "Một trải nghiệm tuyệt vời!";
        if (quote.length() > 1200) throw ApiException.badRequest("QUOTE_TOO_LONG", "Trích dẫn tối đa 1.200 ký tự.");
        String logo = request.logoUrl() == null ? null : request.logoUrl().trim();
        if (logo != null && (logo.length() > 2048 || !(logo.startsWith("https://") || logo.startsWith("http://"))))
            throw ApiException.badRequest("INVALID_LOGO_URL", "Logo phải là URL http/https hợp lệ.");
        String svg = request.imageSvg() == null ? "" : request.imageSvg().trim();
        String lowerSvg = svg.toLowerCase(java.util.Locale.ROOT);
        if (svg.length() > 100_000 || !lowerSvg.startsWith("<svg") || lowerSvg.contains("<script")
                || lowerSvg.contains("<foreignobject") || lowerSvg.contains("javascript:")
                || lowerSvg.contains(" onload=") || lowerSvg.contains(" onclick="))
            throw ApiException.badRequest("INVALID_IMAGE", "Ảnh SVG không hợp lệ hoặc quá lớn.");
        return posts.insert(branch.businessId(), branchId, review.id(), userId, format, template, quote, logo, svg);
    }

    public void delete(String token, UUID branchId, UUID id) {
        requireBranch(token, branchId);
        if (!posts.delete(branchId, id)) throw ApiException.notFound("POST_NOT_FOUND", "Không tìm thấy ảnh đã lưu.");
    }

    private BranchRow requireBranch(String token, UUID branchId) {
        if (branchId == null) throw ApiException.badRequest("BRANCH_REQUIRED", "Vui lòng chọn chi nhánh.");
        return accounts.findBranch(token, branchId).orElseThrow(() -> ApiException.notFound("BRANCH_NOT_FOUND", "Không tìm thấy chi nhánh hoặc bạn không có quyền truy cập."));
    }

    public record CreateRequest(UUID reviewId, String format, String template, String quote, String logoUrl, String imageSvg) {}
}
