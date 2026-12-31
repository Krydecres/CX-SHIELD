package com.cxshield.backend.mobile;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Clock;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import com.cxshield.backend.account.AccountRepository;
import com.cxshield.backend.account.AccountRepository.BranchRow;
import com.cxshield.backend.audit.AuditLogService;
import com.cxshield.backend.common.ApiException;
import com.cxshield.backend.mobile.ReviewInboxRepository.ReplyRow;
import com.cxshield.backend.mobile.ReviewInboxRepository.ReviewRow;
import com.cxshield.backend.mobile.ReviewInboxRepository.TemplateRow;
import com.cxshield.backend.platform.FeatureFlagService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * E35.1 / M6-02 — hộp thư đánh giá Google trên điện thoại: xem đánh giá mới và
 * trả lời ngay, dùng chung dữ liệu với D4-07 khi E12.1 được triển khai.
 */
@Service
public class ReviewInboxService {

	private static final Logger log = LoggerFactory.getLogger(ReviewInboxService.class);

	private static final ObjectMapper JSON = new ObjectMapper();

	private static final int DEFAULT_LIMIT = 30;

	private static final int MAX_LIMIT = 100;

	private static final int MAX_REPLY = 4000;

	private static final int MAX_TEMPLATE = 2000;

	/** D6-12: cờ chi phối toàn bộ hộp thư đánh giá Google. */
	static final String FLAG_GOOGLE_REVIEW_INBOX = "google_review_inbox";

	private final AccountRepository accountRepository;

	private final ReviewInboxRepository repository;

	/** null ở test cũ: bỏ qua kiểm tra cờ. */
	private final FeatureFlagService featureFlagService;

	private final Clock clock;

	/** SCRUM-155 (E12.1): thông tin OAuth Google Business Profile; trống = chưa cấu hình đồng bộ (SCRUM-605: không dùng dữ liệu mẫu). */
	private final String googleAccessToken;

	private final String googleAccountId;

	private final String googleLocationId;

	@Autowired(required = false)
	private AuditLogService auditLogService;

	@Autowired
	public ReviewInboxService(AccountRepository accountRepository, ReviewInboxRepository repository,
			FeatureFlagService featureFlagService,
			@Value("${cxshield.google.business.access-token:}") String googleAccessToken,
			@Value("${cxshield.google.business.account-id:}") String googleAccountId,
			@Value("${cxshield.google.business.location-id:}") String googleLocationId) {
		this(accountRepository, repository, featureFlagService, Clock.systemUTC(), googleAccessToken,
				googleAccountId, googleLocationId);
	}

	ReviewInboxService(AccountRepository accountRepository, ReviewInboxRepository repository, Clock clock) {
		this(accountRepository, repository, null, clock);
	}

	ReviewInboxService(AccountRepository accountRepository, ReviewInboxRepository repository,
			FeatureFlagService featureFlagService, Clock clock) {
		this(accountRepository, repository, featureFlagService, clock, null, null, null);
	}

	ReviewInboxService(AccountRepository accountRepository, ReviewInboxRepository repository,
			FeatureFlagService featureFlagService, Clock clock, String googleAccessToken, String googleAccountId,
			String googleLocationId) {
		this.accountRepository = accountRepository;
		this.repository = repository;
		this.featureFlagService = featureFlagService;
		this.clock = clock;
		this.googleAccessToken = googleAccessToken == null ? "" : googleAccessToken.trim();
		this.googleAccountId = googleAccountId == null ? "" : googleAccountId.trim();
		this.googleLocationId = googleLocationId == null ? "" : googleLocationId.trim();
	}

	boolean isGoogleConfigured() {
		return !googleAccessToken.isBlank() && !googleAccountId.isBlank() && !googleLocationId.isBlank();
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
		BranchRow branch = requireBranch(token, branchId);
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
		// SCRUM-156 (E12.2): đăng trả lời lên Google khi đã cấu hình GBP; ngược lại giữ ở hàng đợi cục bộ.
		String syncStatus = syncReplyToGoogle(review, text) ? "SYNCED" : "QUEUED_LOCAL";
		ReplyRow saved = repository.insertReply(new ReplyRow(UUID.randomUUID(), review.id(), null, text,
				userId.toString(), OffsetDateTime.now(clock), syncStatus));
		recordAudit(token, branch.businessId(), userId, "CREATE", "REVIEW_REPLY", review.id().toString(),
				branchId, null, Map.of("replyContent", text, "syncStatus", syncStatus),
				"Trả lời đánh giá Google của khách hàng");
		return view(review, saved);
	}

	public List<TemplateView> templates(String token, UUID branchId) {
		BranchRow branch = requireBranch(token, branchId);
		return repository.findTemplates(branch.businessId())
			.stream()
			.map(template -> new TemplateView(template.id(), template.content(), template.businessId() == null))
			.toList();
	}

	/** SCRUM-156 (E12.2): tạo mẫu trả lời chuẩn hóa mới cho cơ sở. */
	public TemplateView createTemplate(String token, UUID branchId, String content) {
		return createTemplate(token, null, branchId, content);
	}

	public TemplateView createTemplate(String token, UUID userId, UUID branchId, String content) {
		BranchRow branch = requireBranch(token, branchId);
		String validated = validateTemplateContent(content);
		TemplateRow created = repository.insertTemplate(branch.businessId(), validated);
		recordAudit(token, branch.businessId(), userId, "CREATE", "REPLY_TEMPLATE", created.id().toString(),
				branchId, null, Map.of("content", created.content()), "Tạo mẫu trả lời đánh giá");
		return new TemplateView(created.id(), created.content(), created.businessId() == null);
	}

	/** SCRUM-156 (E12.2): sửa nội dung mẫu trả lời. */
	public TemplateView updateTemplate(String token, UUID branchId, UUID templateId, String content) {
		return updateTemplate(token, null, branchId, templateId, content);
	}

	public TemplateView updateTemplate(String token, UUID userId, UUID branchId, UUID templateId, String content) {
		BranchRow branch = requireBranch(token, branchId);
		String validated = validateTemplateContent(content);
		requireOwnTemplate(branch.businessId(), templateId);
		String previousContent = findTemplateContent(branch.businessId(), templateId);
		TemplateRow updated = repository.updateTemplate(branch.businessId(), templateId, validated)
			.orElseThrow(() -> ApiException.notFound("TEMPLATE_NOT_FOUND", "Không tìm thấy mẫu trả lời."));
		recordAudit(token, branch.businessId(), userId, "UPDATE", "REPLY_TEMPLATE", updated.id().toString(),
				branchId, previousContent == null ? null : Map.of("content", previousContent),
				Map.of("content", updated.content()), "Sửa mẫu trả lời đánh giá");
		return new TemplateView(updated.id(), updated.content(), updated.businessId() == null);
	}

	/** SCRUM-156 (E12.2): xóa mẫu trả lời. */
	public void deleteTemplate(String token, UUID branchId, UUID templateId) {
		deleteTemplate(token, null, branchId, templateId);
	}

	public void deleteTemplate(String token, UUID userId, UUID branchId, UUID templateId) {
		BranchRow branch = requireBranch(token, branchId);
		requireOwnTemplate(branch.businessId(), templateId);
		String previousContent = findTemplateContent(branch.businessId(), templateId);
		if (!repository.deleteTemplate(branch.businessId(), templateId)) {
			throw ApiException.notFound("TEMPLATE_NOT_FOUND", "Không tìm thấy mẫu trả lời.");
		}
		recordAudit(token, branch.businessId(), userId, "DELETE", "REPLY_TEMPLATE", templateId.toString(),
				branchId, previousContent == null ? null : Map.of("content", previousContent), null,
				"Xóa mẫu trả lời đánh giá");
	}

	private void requireOwnTemplate(UUID businessId, UUID templateId) {
		boolean shared = repository.findTemplates(businessId).stream()
			.anyMatch(t -> templateId.equals(t.id()) && t.businessId() == null);
		if (shared) {
			throw ApiException.forbidden("Đây là mẫu chung của hệ thống, không sửa hoặc xoá được. Hãy thêm mẫu riêng cho cơ sở.");
		}
	}

	private String findTemplateContent(UUID businessId, UUID templateId) {
		return repository.findTemplates(businessId).stream()
			.filter(t -> templateId.equals(t.id()))
			.map(TemplateRow::content)
			.findFirst()
			.orElse(null);
	}

	private void recordAudit(String token, UUID businessId, UUID userId, String action, String objectType,
			String objectId, UUID branchId, Map<String, Object> beforeData, Map<String, Object> afterData,
			String reason) {
		if (auditLogService != null && userId != null) {
			auditLogService.recordForUser(token, businessId, userId, action, objectType, objectId, branchId,
					beforeData, afterData, reason);
		}
	}

	private static String validateTemplateContent(String content) {
		if (content == null || content.isBlank()) {
			throw ApiException.badRequest("TEMPLATE_CONTENT_REQUIRED", "Vui lòng nhập nội dung mẫu trả lời.");
		}
		String text = content.trim();
		if (text.length() > MAX_TEMPLATE) {
			throw ApiException.unprocessable("TEMPLATE_CONTENT_TOO_LONG",
					"Nội dung mẫu không được vượt quá " + MAX_TEMPLATE + " ký tự.");
		}
		return text;
	}

	/**
	 * SCRUM-155 (E12.1): đồng bộ đánh giá về hộp thư.
	 *
	 * <p>SCRUM-605: chỉ nhập đánh giá THẬT từ Google Business Profile. Khi chưa
	 * cấu hình OAuth hoặc Google gọi lỗi thì KHÔNG chèn bất kỳ đánh giá mẫu nào —
	 * trả mode NOT_CONFIGURED / GOOGLE_ERROR với số lượng 0 để UI hiển thị trạng
	 * thái rỗng/thông báo rõ ràng thay vì dữ liệu bịa sẵn.</p>
	 */
	public SyncResult sync(String token, UUID userId, UUID branchId) {
		BranchRow branch = requireBranch(token, branchId);
		if (!repository.isAvailable()) {
			return new SyncResult(branchId, "UNAVAILABLE", 0, 0, 0);
		}
		if (!isGoogleConfigured()) {
			return new SyncResult(branchId, "NOT_CONFIGURED", 0, 0, 0);
		}
		List<SyncedReview> fetched;
		try {
			fetched = fetchFromGoogle();
		}
		catch (RuntimeException ex) {
			log.warn("Đồng bộ Google Business Profile thất bại, không nhập đánh giá nào: {}",
					ex.getMessage());
			return new SyncResult(branchId, "GOOGLE_ERROR", 0, 0, 0);
		}
		int imported = 0;
		int skipped = 0;
		for (SyncedReview review : fetched) {
			boolean inserted = repository.insertReviewIfAbsent(branch.businessId(), review.externalReviewId(),
					new ReviewRow(UUID.randomUUID(), branchId, review.author(), review.rating(), review.content(),
							review.reviewTime(), "PENDING", OffsetDateTime.now(clock), review.externalReviewId()));
			if (inserted) {
				imported++;
			}
			else {
				skipped++;
			}
		}
		return new SyncResult(branchId, "GOOGLE_API", imported, skipped, fetched.size());
	}

	private List<SyncedReview> fetchFromGoogle() {
		String url = "https://mybusiness.googleapis.com/v4/accounts/" + googleAccountId
				+ "/locations/" + googleLocationId + "/reviews?pageSize=50";
		HttpRequest request = HttpRequest.newBuilder(URI.create(url))
			.header("Authorization", "Bearer " + googleAccessToken)
			.timeout(Duration.ofSeconds(20))
			.GET()
			.build();
		try {
			HttpResponse<String> response = HttpClient.newHttpClient()
				.send(request, HttpResponse.BodyHandlers.ofString());
			if (response.statusCode() < 200 || response.statusCode() >= 300) {
				throw new IllegalStateException("Google API trả HTTP " + response.statusCode());
			}
			JsonNode root = JSON.readTree(response.body());
			List<SyncedReview> reviews = new ArrayList<>();
			for (JsonNode node : root.path("reviews")) {
				String externalId = node.path("name").asText(null);
				if (externalId == null || externalId.isBlank()) {
					continue;
				}
				int rating = parseStarRating(node.path("starRating").asText(""));
				if (rating <= 0) {
					continue;
				}
				String author = node.path("reviewer").path("displayName").asText("Khách Google");
				String content = node.path("comment").asText("");
				OffsetDateTime reviewTime = parseOffsetDateTime(node.path("createTime").asText(null));
				reviews.add(new SyncedReview(externalId, author, rating, content, reviewTime));
			}
			return reviews;
		}
		catch (IllegalStateException ex) {
			throw ex;
		}
		catch (Exception ex) {
			throw new IllegalStateException("Không gọi được Google Business Profile API.", ex);
		}
	}

	private boolean syncReplyToGoogle(ReviewRow review, String text) {
		if (!isGoogleConfigured()) {
			return false;
		}
		String externalId = review.externalReviewId();
		if (externalId == null || externalId.isBlank() || externalId.startsWith("local-")) {
			return false;
		}
		String url = externalId.startsWith("accounts/")
				? "https://mybusiness.googleapis.com/v4/" + externalId + "/reply"
				: "https://mybusiness.googleapis.com/v4/accounts/" + googleAccountId
						+ "/locations/" + googleLocationId + "/reviews/" + externalId + "/reply";
		try {
			String body = JSON.writeValueAsString(Map.of("comment", text));
			HttpRequest request = HttpRequest.newBuilder(URI.create(url))
				.header("Authorization", "Bearer " + googleAccessToken)
				.header("Content-Type", "application/json")
				.timeout(Duration.ofSeconds(20))
				.PUT(HttpRequest.BodyPublishers.ofString(body))
				.build();
			HttpResponse<String> response = HttpClient.newHttpClient()
				.send(request, HttpResponse.BodyHandlers.ofString());
			return response.statusCode() >= 200 && response.statusCode() < 300;
		}
		catch (Exception ex) {
			log.warn("Không đăng được trả lời lên Google (đánh giá {}), sẽ giữ trạng thái QUEUED_LOCAL: {}",
					review.id(), ex.getMessage());
			return false;
		}
	}

	private static int parseStarRating(String value) {
		if (value == null || value.isBlank()) {
			return 0;
		}
		return switch (value.trim().toUpperCase(java.util.Locale.ROOT)) {
			case "ONE", "1" -> 1;
			case "TWO", "2" -> 2;
			case "THREE", "3" -> 3;
			case "FOUR", "4" -> 4;
			case "FIVE", "5" -> 5;
			default -> 0;
		};
	}

	private OffsetDateTime parseOffsetDateTime(String value) {
		if (value == null || value.isBlank()) {
			return OffsetDateTime.now(clock);
		}
		try {
			return OffsetDateTime.parse(value);
		}
		catch (RuntimeException ignored) {
			try {
				return java.time.Instant.parse(value).atOffset(java.time.ZoneOffset.UTC);
			}
			catch (RuntimeException ignoredAgain) {
				return OffsetDateTime.now(clock);
			}
		}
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
				reply == null ? null : reply.repliedAt(), reply == null ? null : reply.syncStatus());
	}

	public record InboxView(boolean available, int total, List<ReviewView> items) {
	}

	public record ReviewView(UUID id, String author, int rating, String content, OffsetDateTime reviewTime,
			boolean replied, String replyContent, OffsetDateTime repliedAt, String replySyncStatus) {

		public ReviewView(UUID id, String author, int rating, String content, OffsetDateTime reviewTime,
				boolean replied, String replyContent, OffsetDateTime repliedAt) {
			this(id, author, rating, content, reviewTime, replied, replyContent, repliedAt, null);
		}
	}

	/** {@code shared}: mẫu chung của hệ thống, cơ sở dùng được nhưng không sửa hay xoá được. */
	public record TemplateView(UUID id, String content, boolean shared) {
	}

	public record ReplyRequest(String content) {
	}

	public record TemplateRequest(String content) {
	}

	/** SCRUM-155 (E12.1): kết quả một lượt đồng bộ đánh giá vào hộp thư. */
	public record SyncResult(UUID branchId, String mode, int imported, int skipped, int total) {
	}

	private record SyncedReview(String externalReviewId, String author, int rating, String content,
			OffsetDateTime reviewTime) {
	}
}
