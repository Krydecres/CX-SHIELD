package com.cxshield.backend.mobile;

import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Repository;

import com.cxshield.backend.config.SmokeTestMode;
import com.cxshield.backend.db.Db;
import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/**
 * E35.1 / M6-02 — hộp thư đánh giá Google trên bản di động (mặt di động của D4-07).
 *
 * <p>SCRUM-155/156 (E12.1–E12.2): bảng google_reviews / review_replies /
 * reply_templates được tạo bởi migration {@code database/migrations/n6_e12_google_review_inbox.sql}.
 * Kho này vẫn đọc phòng thủ: khi chưa chạy migration (hoặc chạy ở chế độ smoke
 * không có CSDL) thì báo {@code available = false} / dùng bộ nhớ trong, để app
 * hiện thông báo thay vì lỗi và hoạt động ngay sau khi migration được áp dụng.</p>
 */
@Repository
public class ReviewInboxRepository {

	private final Db db;

	private final boolean smokeMode;

	private final Map<UUID, ReviewRow> reviewStore = new LinkedHashMap<>();

	private final Map<UUID, ReplyRow> replyStore = new LinkedHashMap<>();

	/** SCRUM-156 (E12.2): thư viện mẫu trả lời ở chế độ smoke (kèm khóa chống trùng khi đồng bộ mẫu). */
	private final Map<UUID, TemplateRow> templateStore = new LinkedHashMap<>();

	/** SCRUM-155 (E12.1): khóa (branchId:externalReviewId) đã nhập ở chế độ smoke để đồng bộ idempotent. */
	private final java.util.Set<String> syncedExternalKeys = new java.util.HashSet<>();

	private Boolean available;

	public ReviewInboxRepository() {
		this(null, true);
	}

	@Autowired
	public ReviewInboxRepository(Db db,
			@Autowired(required = false) SmokeTestMode smokeTestMode) {
		this(db, smokeTestMode != null && smokeTestMode.isEnabled());
	}

	ReviewInboxRepository(Db db, boolean smokeMode) {
		this.db = db;
		this.smokeMode = smokeMode || db == null || !db.isEnabled();
	}

	public boolean isAvailable() {
		if (smokeMode) {
			return available == null || available;
		}
		if (available == null) {
			try {
				db.list(db.service(), ReviewRow.class, "select id from google_reviews limit 1");
				available = Boolean.TRUE;
			}
			catch (Exception e) {
				available = Boolean.FALSE;
			}
		}
		return available;
	}

	public List<ReviewRow> findByBranch(UUID branchId, String replyStatus, int limit) {
		if (!isAvailable()) {
			return List.of();
		}
		if (smokeMode) {
			return reviewStore.values()
				.stream()
				.filter(r -> branchId.equals(r.branchId()))
				.filter(r -> replyStatus == null || replyStatus.isBlank() || replyStatus.equalsIgnoreCase(r.replyStatus()))
				.limit(limit)
				.toList();
		}
		String status = replyStatus == null || replyStatus.isBlank() ? null
				: replyStatus.toUpperCase(java.util.Locale.ROOT);
		return db.list(db.service(), ReviewRow.class, """
				select * from google_reviews
				where branch_id = ? and (?::text is null or reply_status::text = ?::text)
				order by review_time desc
				limit ?
				""", branchId, status, status, limit);
	}

	public Optional<ReviewRow> findById(UUID branchId, UUID reviewId) {
		if (!isAvailable()) {
			return Optional.empty();
		}
		if (smokeMode) {
			return Optional.ofNullable(reviewStore.get(reviewId))
				.filter(r -> branchId.equals(r.branchId()));
		}
		return db.one(db.service(), ReviewRow.class, "select * from google_reviews where id = ? and branch_id = ?",
				reviewId, branchId);
	}

	/** Phản hồi mới nhất cho từng đánh giá; mỗi đánh giá chỉ trả lời một lần. */
	public Map<UUID, ReplyRow> findReplies(List<UUID> reviewIds) {
		if (!isAvailable() || reviewIds == null || reviewIds.isEmpty()) {
			return Map.of();
		}
		Map<UUID, ReplyRow> replies = new LinkedHashMap<>();
		if (smokeMode) {
			for (ReplyRow reply : replyStore.values()) {
				if (reviewIds.contains(reply.googleReviewId())) {
					replies.put(reply.googleReviewId(), reply);
				}
			}
			return replies;
		}
		db.list(db.service(), ReplyRow.class, "select * from review_replies where google_review_id = any(?::uuid[])",
				reviewIds)
			.forEach(reply -> replies.putIfAbsent(reply.googleReviewId(), reply));
		return replies;
	}

	public ReplyRow insertReply(ReplyRow reply) {
		if (smokeMode) {
			replyStore.put(reply.id(), reply);
			return reply;
		}
		Map<String, Object> body = new LinkedHashMap<>();
		body.put("id", reply.id());
		body.put("google_review_id", reply.googleReviewId());
		// SCRUM-155/156 (E12.1–E12.2): hai nhóm cột tên gọi song song cho cùng một dữ liệu.
		body.put("review_id", reply.googleReviewId());
		body.put("template_id", reply.templateId());
		body.put("content", reply.content());
		body.put("reply_text", reply.content());
		body.put("replied_by", reply.repliedBy());
		body.put("replied_by_user_id", parseUuidOrNull(reply.repliedBy()));
		body.put("sync_status", reply.syncStatus() == null ? "QUEUED_LOCAL" : reply.syncStatus());
		body.put("replied_at", reply.repliedAt().toString());
		db.insert(db.service(), "review_replies", body);
		db.update(db.service(), "update google_reviews set reply_status = 'REPLIED' where id = ?", reply.googleReviewId());
		return reply;
	}

	public List<TemplateRow> findTemplates(UUID businessId) {
		if (!isAvailable()) {
			return List.of();
		}
		if (smokeMode) {
			seedDefaultTemplatesIfEmpty();
			return templateStore.values()
				.stream()
				.filter(t -> t.businessId() == null || businessId.equals(t.businessId()))
				.toList();
		}
		// Mẫu riêng của cơ sở + mẫu toàn cục hệ thống (business_id NULL) từ migration E12.
		return db.list(db.service(), TemplateRow.class,
				"select * from reply_templates where business_id = ? or business_id is null "
						+ "order by (business_id is null), usage desc",
				businessId);
	}

	/** SCRUM-156 (E12.2): tạo mẫu trả lời mới cho cơ sở. */
	public TemplateRow insertTemplate(UUID businessId, String content) {
		TemplateRow row = new TemplateRow(UUID.randomUUID(), businessId, content, "GENERAL");
		if (smokeMode) {
			templateStore.put(row.id(), row);
			return row;
		}
		Map<String, Object> body = new LinkedHashMap<>();
		body.put("id", row.id());
		body.put("business_id", businessId);
		body.put("type", "GENERAL");
		body.put("content", content);
		body.put("usage", "GENERAL");
		return db.insertReturning(db.service(), TemplateRow.class, "reply_templates", body).orElse(row);
	}

	/** SCRUM-156 (E12.2): sửa nội dung mẫu (của cơ sở hoặc mẫu toàn cục). */
	public Optional<TemplateRow> updateTemplate(UUID businessId, UUID templateId, String content) {
		if (smokeMode) {
			TemplateRow current = templateStore.get(templateId);
			if (current == null || !(current.businessId() == null || businessId.equals(current.businessId()))) {
				return Optional.empty();
			}
			TemplateRow updated = new TemplateRow(current.id(), current.businessId(), content, current.usage());
			templateStore.put(templateId, updated);
			return Optional.of(updated);
		}
		Map<String, Object> body = new LinkedHashMap<>();
		body.put("content", content);
		return db.updateColumnsReturning(db.service(), TemplateRow.class, "reply_templates", body,
				"id = ? and (business_id = ? or business_id is null)", templateId, businessId)
			.stream()
			.findFirst();
	}

	/** SCRUM-156 (E12.2): xóa mẫu trả lời. */
	public boolean deleteTemplate(UUID businessId, UUID templateId) {
		if (smokeMode) {
			TemplateRow current = templateStore.get(templateId);
			if (current == null || !(current.businessId() == null || businessId.equals(current.businessId()))) {
				return false;
			}
			templateStore.remove(templateId);
			return true;
		}
		return db.update(db.service(),
				"delete from reply_templates where id = ? and (business_id = ? or business_id is null)",
				templateId, businessId) > 0;
	}

	/**
	 * SCRUM-155 (E12.1): nhập một đánh giá từ nguồn đồng bộ nếu chưa tồn tại
	 * (chống trùng theo external_review_id trong chi nhánh). Trả true nếu là dòng mới.
	 */
	public boolean insertReviewIfAbsent(UUID businessId, String externalReviewId, ReviewRow row) {
		if (!isAvailable()) {
			return false;
		}
		if (smokeMode) {
			String key = row.branchId() + ":" + externalReviewId;
			if (!syncedExternalKeys.add(key)) {
				return false;
			}
			syncedExternalKeys.add(row.branchId() + ":" + row.id());
			reviewStore.put(row.id(), row);
			return true;
		}
		return db.one(db.service(), ReviewRow.class, """
				insert into google_reviews (id, business_id, branch_id, external_review_id, author, reviewer_name,
				                            rating, content, comment, review_time, reply_status, synced_at)
				values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
				on conflict (branch_id, external_review_id) do nothing
				returning *
				""", row.id(), businessId, row.branchId(), externalReviewId, row.author(), row.author(),
				row.rating(), row.content(), row.content(), row.reviewTime(), row.replyStatus(), row.syncedAt())
			.isPresent();
	}

	private void seedDefaultTemplatesIfEmpty() {
		if (!templateStore.isEmpty()) {
			return;
		}
		addSmokeTemplate(null,
				"Cảm ơn bạn đã dành thời gian đánh giá! Đội ngũ rất vui khi được phục vụ bạn và mong sớm gặp lại bạn trong những lần ghé tiếp theo.",
				"THANK_YOU");
		addSmokeTemplate(null,
				"Xin lỗi bạn vì trải nghiệm chưa trọn vẹn. Chúng tôi đã ghi nhận góp ý và đang kiểm tra lại để khắc phục. Rất mong bạn cho cơ hội được phục vụ tốt hơn trong lần ghé tới!",
				"APOLOGY");
		addSmokeTemplate(null,
				"Cảm ơn góp ý quý báu của bạn. Ý kiến của bạn giúp chúng tôi cải thiện chất lượng món ăn và cách phục vụ mỗi ngày. Trân trọng cảm ơn bạn!",
				"IMPROVEMENT");
	}

	private void addSmokeTemplate(UUID businessId, String content, String usage) {
		TemplateRow row = new TemplateRow(UUID.randomUUID(), businessId, content, usage);
		templateStore.put(row.id(), row);
	}

	private static UUID parseUuidOrNull(String value) {
		if (value == null || value.isBlank()) {
			return null;
		}
		try {
			return UUID.fromString(value.trim());
		}
		catch (IllegalArgumentException ex) {
			return null;
		}
	}

	/** Chỉ dùng cho test/smoke: mô phỏng trạng thái E12.1 chưa được triển khai. */
	void markUnavailable() {
		this.available = Boolean.FALSE;
	}

	/** Chỉ dùng cho test/smoke: nạp sẵn một đánh giá. */
	void seedReview(ReviewRow row) {
		reviewStore.put(row.id(), row);
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record ReviewRow(UUID id, @JsonAlias("branch_id") UUID branchId, String author, Integer rating,
			String content, @JsonAlias("review_time") OffsetDateTime reviewTime,
			@JsonAlias("reply_status") String replyStatus, @JsonAlias("synced_at") OffsetDateTime syncedAt,
			@JsonAlias("external_review_id") String externalReviewId) {

		public ReviewRow(UUID id, UUID branchId, String author, Integer rating, String content,
				OffsetDateTime reviewTime, String replyStatus, OffsetDateTime syncedAt) {
			this(id, branchId, author, rating, content, reviewTime, replyStatus, syncedAt, null);
		}
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record ReplyRow(UUID id, @JsonAlias("google_review_id") UUID googleReviewId,
			@JsonAlias("template_id") UUID templateId, String content, @JsonAlias("replied_by") String repliedBy,
			@JsonAlias("replied_at") OffsetDateTime repliedAt,
			@JsonAlias("sync_status") String syncStatus) {

		public ReplyRow(UUID id, UUID googleReviewId, UUID templateId, String content, String repliedBy,
				OffsetDateTime repliedAt) {
			this(id, googleReviewId, templateId, content, repliedBy, repliedAt, "QUEUED_LOCAL");
		}
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record TemplateRow(UUID id, @JsonAlias("business_id") UUID businessId, String content, String usage) {
	}
}
