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
 * <p>
 * Ba bảng google_reviews / review_replies / reply_templates thuộc E12.1–E12.2 của
 * Người 4 và hiện chưa được tạo. Kho này đọc phòng thủ: thiếu bảng thì báo
 * {@code available = false} để app hiện thông báo thay vì lỗi, và tự hoạt động
 * ngay khi E12.1 được triển khai mà không phải sửa mã.
 */
@Repository
public class ReviewInboxRepository {

	private final Db db;

	private final boolean smokeMode;

	private final Map<UUID, ReviewRow> reviewStore = new LinkedHashMap<>();

	private final Map<UUID, ReplyRow> replyStore = new LinkedHashMap<>();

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
		body.put("template_id", reply.templateId());
		body.put("content", reply.content());
		body.put("replied_by", reply.repliedBy());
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
			return List.of();
		}
		return db.list(db.service(), TemplateRow.class,
				"select * from reply_templates where business_id = ? order by usage desc", businessId);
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
			@JsonAlias("reply_status") String replyStatus, @JsonAlias("synced_at") OffsetDateTime syncedAt) {
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record ReplyRow(UUID id, @JsonAlias("google_review_id") UUID googleReviewId,
			@JsonAlias("template_id") UUID templateId, String content, @JsonAlias("replied_by") String repliedBy,
			@JsonAlias("replied_at") OffsetDateTime repliedAt) {
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record TemplateRow(UUID id, @JsonAlias("business_id") UUID businessId, String content, String usage) {
	}
}
