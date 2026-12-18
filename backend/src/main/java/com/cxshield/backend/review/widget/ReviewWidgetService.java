package com.cxshield.backend.review.widget;

import java.security.SecureRandom;
import java.time.OffsetDateTime;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import com.cxshield.backend.account.AccountRepository;
import com.cxshield.backend.account.AccountRepository.BranchRow;
import com.cxshield.backend.account.AccountRepository.MembershipRow;
import com.cxshield.backend.common.ApiException;
import com.cxshield.backend.review.widget.ReviewWidgetRepository.ReviewRow;
import com.cxshield.backend.review.widget.ReviewWidgetRepository.WidgetRow;

@Service
public class ReviewWidgetService {
	private static final Set<String> LAYOUTS = Set.of("BADGE", "CAROUSEL", "GRID", "LIST");
	private static final Set<String> WRITE_ROLES = Set.of("OWNER", "BRANCH_MANAGER");
	private static final SecureRandom RANDOM = new SecureRandom();
	private final AccountRepository accounts;
	private final ReviewWidgetRepository repository;

	public ReviewWidgetService(AccountRepository accounts, ReviewWidgetRepository repository) {
		this.accounts = accounts;
		this.repository = repository;
	}

	public List<WidgetView> list(String token, UUID userId, UUID businessId) {
		requireMembership(token, userId, businessId, false);
		return repository.findByBusiness(businessId).stream().map(ReviewWidgetService::view).toList();
	}

	public WidgetView create(String token, UUID userId, UUID businessId, WidgetRequest request) {
		requireMembership(token, userId, businessId, true);
		Validated values = validate(request);
		requireBranch(token, businessId, values.branchId());
		WidgetRow row = new WidgetRow(UUID.randomUUID(), businessId, values.branchId(), values.layout(),
				values.minRating(), newEmbedToken(), OffsetDateTime.now(), OffsetDateTime.now());
		return view(repository.insert(row));
	}

	public WidgetView update(String token, UUID userId, UUID businessId, UUID widgetId, WidgetRequest request) {
		requireMembership(token, userId, businessId, true);
		Validated values = validate(request);
		requireBranch(token, businessId, values.branchId());
		return repository.update(businessId, widgetId, values.layout(), values.minRating(), values.branchId())
				.map(ReviewWidgetService::view)
				.orElseThrow(() -> ApiException.notFound("REVIEW_WIDGET_NOT_FOUND", "Không tìm thấy widget đánh giá."));
	}

	public void delete(String token, UUID userId, UUID businessId, UUID widgetId) {
		requireMembership(token, userId, businessId, true);
		if (!repository.delete(businessId, widgetId)) {
			throw ApiException.notFound("REVIEW_WIDGET_NOT_FOUND", "Không tìm thấy widget đánh giá.");
		}
	}

	public WidgetEmbedView loadEmbed(String token) {
		if (token == null || token.length() < 32 || token.length() > 100) {
			throw ApiException.notFound("REVIEW_WIDGET_NOT_FOUND", "Widget không tồn tại.");
		}
		WidgetRow widget = repository.findByToken(token)
				.orElseThrow(() -> ApiException.notFound("REVIEW_WIDGET_NOT_FOUND", "Widget không tồn tại."));
		String name = repository.businessName(widget.businessId())
				.orElseThrow(() -> ApiException.notFound("REVIEW_WIDGET_NOT_FOUND", "Widget không tồn tại."));
		List<ReviewRow> reviews = repository.findPublicReviews(widget);
		return new WidgetEmbedView(name, widget.layout(), widget.minRating(), reviews);
	}

	private MembershipRow requireMembership(String token, UUID userId, UUID businessId, boolean write) {
		if (userId == null) throw new ApiException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Yêu cầu đăng nhập.");
		MembershipRow membership = accounts.findActiveMemberships(token, userId).stream()
				.filter(m -> businessId.equals(m.businessId()))
				.filter(m -> m.status() == null || "ACTIVE".equalsIgnoreCase(m.status()))
				.findFirst().orElseThrow(() -> ApiException.forbidden("Bạn không có quyền truy cập cơ sở này."));
		if (write) {
			String role = membership.roleName() == null ? "" : membership.roleName().trim().toUpperCase(Locale.ROOT);
			if (!WRITE_ROLES.contains(role)) throw ApiException.forbidden("Chỉ Chủ cơ sở hoặc Quản lý chi nhánh được cấu hình widget.");
		}
		return membership;
	}

	private void requireBranch(String token, UUID businessId, UUID branchId) {
		if (branchId == null) return;
		accounts.findBranch(token, branchId)
				.filter(row -> businessId.equals(row.businessId()))
				.orElseThrow(() -> ApiException.badRequest("BRANCH_INVALID", "Chi nhánh không thuộc cơ sở này."));
	}

	private static Validated validate(WidgetRequest request) {
		if (request == null) throw ApiException.badRequest("WIDGET_CONFIG_REQUIRED", "Vui lòng nhập cấu hình widget.");
		String layout = request.layout() == null ? "CAROUSEL" : request.layout().trim().toUpperCase(Locale.ROOT);
		if (!LAYOUTS.contains(layout)) throw ApiException.badRequest("WIDGET_LAYOUT_INVALID", "Kiểu hiển thị không hợp lệ.");
		int minRating = request.minRating() == null ? 4 : request.minRating();
		if (minRating < 1 || minRating > 5) throw ApiException.badRequest("WIDGET_RATING_INVALID", "Ngưỡng sao phải từ 1 đến 5.");
		return new Validated(request.branchId(), layout, minRating);
	}

	private static String newEmbedToken() {
		byte[] bytes = new byte[32];
		RANDOM.nextBytes(bytes);
		return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
	}

	private static WidgetView view(WidgetRow row) {
		return new WidgetView(row.id(), row.businessId(), row.branchId(), row.layout(), row.minRating(),
				row.embedToken(), row.createdAt(), row.updatedAt());
	}

	private record Validated(UUID branchId, String layout, int minRating) { }
	public record WidgetRequest(UUID branchId, String layout, Integer minRating) { }
	public record WidgetView(UUID id, UUID businessId, UUID branchId, String layout, Integer minRating,
			String embedToken, OffsetDateTime createdAt, OffsetDateTime updatedAt) { }
	public record WidgetEmbedView(String businessName, String layout, Integer minRating, List<ReviewRow> reviews) { }
}
