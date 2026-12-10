package com.cxshield.backend.mobile;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import com.cxshield.backend.account.AccountRepository;
import com.cxshield.backend.account.AccountRepository.BranchRow;
import com.cxshield.backend.common.ApiException;
import com.cxshield.backend.mobile.ReviewInboxRepository.ReplyRow;
import com.cxshield.backend.mobile.ReviewInboxRepository.ReviewRow;
import com.cxshield.backend.mobile.ReviewInboxRepository.TemplateRow;
import com.cxshield.backend.platform.FeatureFlagService;

/**
 * E35.1 / M6-02 — hộp thư đánh giá Google trên điện thoại: xem đánh giá mới và
 * trả lời ngay, dùng chung dữ liệu với D4-07 khi E12.1 được triển khai.
 */
@Service
public class ReviewInboxService {

	private static final int DEFAULT_LIMIT = 30;

	private static final int MAX_LIMIT = 100;

	private static final int MAX_REPLY = 4000;

	/** D6-12: cờ chi phối toàn bộ hộp thư đánh giá Google. */
	static final String FLAG_GOOGLE_REVIEW_INBOX = "google_review_inbox";

	private final AccountRepository accountRepository;

	private final ReviewInboxRepository repository;

	/** null ở test cũ: bỏ qua kiểm tra cờ. */
	private final FeatureFlagService featureFlagService;

	private final Clock clock;

	@Autowired
	public ReviewInboxService(AccountRepository accountRepository, ReviewInboxRepository repository,
			FeatureFlagService featureFlagService) {
		this(accountRepository, repository, featureFlagService, Clock.systemUTC());
	}

	ReviewInboxService(AccountRepository accountRepository, ReviewInboxRepository repository, Clock clock) {
		this(accountRepository, repository, null, clock);
	}

	ReviewInboxService(AccountRepository accountRepository, ReviewInboxRepository repository,
			FeatureFlagService featureFlagService, Clock clock) {
		this.accountRepository = accountRepository;
		this.repository = repository;
		this.featureFlagService = featureFlagService;
		this.clock = clock;
	}

	public InboxView list(String token, UUID branchId, String status, Integer limit) {
		requireBranch(token, branchId);
		int size = limit == null ? DEFAULT_LIMIT : Math.max(1, Math.min(limit, MAX_LIMIT));
		List<ReviewRow> rows = repository.findByBranch(branchId, status, size);
		var replies = repository.findReplies(rows.stream().map(ReviewRow::id).toList());
		List<ReviewView> items = rows.stream().map(row -> view(row, replies.get(row.id()))).toList();
		return new InboxView(repository.isAvailable(), items.size(), items);
	}

	public ReviewView reply(String token, UUID userId, UUID branchId, UUID reviewId, String content) {
		requireBranch(token, branchId);
		if (!repository.isAvailable()) {
			throw ApiException.badRequest("REVIEW_INBOX_UNAVAILABLE",
					"Hộp thư đánh giá Google chưa được kết nối (chờ E12.1).");
		}
		ReviewRow review = repository.findById(branchId, reviewId)
			.orElseThrow(() -> ApiException.notFound("REVIEW_NOT_FOUND",
					"Không tìm thấy đánh giá hoặc đánh giá không thuộc chi nhánh này."));
		if (content == null || content.isBlank()) {
			throw ApiException.badRequest("CONTENT_REQUIRED", "Vui lòng nhập nội dung trả lời.");
		}
		String text = content.trim();
		if (text.length() > MAX_REPLY) {
			throw ApiException.unprocessable("CONTENT_TOO_LONG",
					"Nội dung trả lời không được vượt quá " + MAX_REPLY + " ký tự.");
		}
		ReplyRow saved = repository.insertReply(new ReplyRow(UUID.randomUUID(), review.id(), null, text,
				userId.toString(), OffsetDateTime.now(clock)));
		return view(review, saved);
	}

	public List<TemplateView> templates(String token, UUID branchId) {
		BranchRow branch = requireBranch(token, branchId);
		return repository.findTemplates(branch.businessId())
			.stream()
			.map(template -> new TemplateView(template.id(), template.content()))
			.toList();
	}

	private BranchRow requireBranch(String token, UUID branchId) {
		if (branchId == null) {
			throw ApiException.badRequest("BRANCH_REQUIRED", "Vui lòng chọn chi nhánh.");
		}
		BranchRow branch = accountRepository.findBranch(token, branchId)
			.orElseThrow(() -> ApiException.notFound("BRANCH_NOT_FOUND",
					"Không tìm thấy chi nhánh hoặc bạn không có quyền truy cập."));
		// D6-12: cờ tắt thì API cũng phải tắt, không chỉ ẩn menu trên giao diện.
		if (featureFlagService != null
				&& !featureFlagService.isEnabled(branch.businessId(), FLAG_GOOGLE_REVIEW_INBOX)) {
			throw new ApiException(HttpStatus.FORBIDDEN, "FEATURE_DISABLED",
					"Tính năng Đánh giá Google đang tắt cho cơ sở này.");
		}
		return branch;
	}

	private static ReviewView view(ReviewRow row, ReplyRow reply) {
		boolean replied = reply != null || "REPLIED".equalsIgnoreCase(row.replyStatus());
		return new ReviewView(row.id(), row.author(), row.rating() == null ? 0 : row.rating(), row.content(),
				row.reviewTime(), replied, reply == null ? null : reply.content(),
				reply == null ? null : reply.repliedAt());
	}

	public record InboxView(boolean available, int total, List<ReviewView> items) {
	}

	public record ReviewView(UUID id, String author, int rating, String content, OffsetDateTime reviewTime,
			boolean replied, String replyContent, OffsetDateTime repliedAt) {
	}

	public record TemplateView(UUID id, String content) {
	}

	public record ReplyRequest(String content) {
	}
}
