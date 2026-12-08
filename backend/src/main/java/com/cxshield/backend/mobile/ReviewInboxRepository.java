package com.cxshield.backend.mobile;

import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Repository;

import com.cxshield.backend.config.SmokeTestMode;
import com.cxshield.backend.supabase.SupabaseAdminClient;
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

	private static final ParameterizedTypeReference<List<ReviewRow>> REVIEWS = new ParameterizedTypeReference<>() {
	};

	private static final ParameterizedTypeReference<List<ReplyRow>> REPLIES = new ParameterizedTypeReference<>() {
	};

	private static final ParameterizedTypeReference<List<TemplateRow>> TEMPLATES = new ParameterizedTypeReference<>() {
	};

	private final SupabaseAdminClient supabase;

	private final boolean smokeMode;

	private final Map<UUID, ReviewRow> reviewStore = new LinkedHashMap<>();

	private final Map<UUID, ReplyRow> replyStore = new LinkedHashMap<>();

	private Boolean available;

	public ReviewInboxRepository() {
		this(null, true);
	}

	@Autowired
	public ReviewInboxRepository(SupabaseAdminClient supabase,
			@Autowired(required = false) SmokeTestMode smokeTestMode) {
		this(supabase, smokeTestMode != null && smokeTestMode.isEnabled());
	}

	ReviewInboxRepository(SupabaseAdminClient supabase, boolean smokeMode) {
		this.supabase = supabase;
		this.smokeMode = smokeMode || supabase == null || !supabase.isEnabled();
	}

	public boolean isAvailable() {
		if (smokeMode) {
			return available == null || available;
		}
		if (available == null) {
			try {
				supabase.select("google_reviews", Map.of("select", "id", "limit", "1"), REVIEWS);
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
		Map<String, String> query = new LinkedHashMap<>();
		query.put("select", "*");
		query.put("branch_id", "eq." + branchId);
		query.put("order", "review_time.desc");
		query.put("limit", String.valueOf(limit));
		if (replyStatus != null && !replyStatus.isBlank()) {
			query.put("reply_status", "eq." + replyStatus.toUpperCase(java.util.Locale.ROOT));
		}
		return supabase.select("google_reviews", query, REVIEWS);
	}

	public Optional<ReviewRow> findById(UUID branchId, UUID reviewId) {
		if (!isAvailable()) {
			return Optional.empty();
		}
		if (smokeMode) {
			return Optional.ofNullable(reviewStore.get(reviewId))
				.filter(r -> branchId.equals(r.branchId()));
		}
		return supabase
			.select("google_reviews", Map.of("select", "*", "id", "eq." + reviewId, "branch_id", "eq." + branchId),
					REVIEWS)
			.stream()
			.findFirst();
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
		String inList = reviewIds.stream().map(UUID::toString).reduce((a, b) -> a + "," + b).orElse("");
		supabase.select("review_replies", Map.of("select", "*", "google_review_id", "in.(" + inList + ")"), REPLIES)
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
		supabase.insertWithoutReturn("review_replies", body);
		supabase.update("google_reviews", Map.of("id", "eq." + reply.googleReviewId()),
				Map.of("reply_status", "REPLIED"));
		return reply;
	}

	public List<TemplateRow> findTemplates(UUID businessId) {
		if (!isAvailable()) {
			return List.of();
		}
		if (smokeMode) {
			return List.of();
		}
		return supabase.select("reply_templates",
				Map.of("select", "*", "business_id", "eq." + businessId, "order", "usage.desc"), TEMPLATES);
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
