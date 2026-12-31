package com.cxshield.backend.review.autoreply;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Repository;

import com.cxshield.backend.config.SmokeTestMode;
import com.cxshield.backend.db.DatabaseException;
import com.cxshield.backend.db.Db;
import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/**
 * SCRUM-292 (E12.3 / D4-08): Kho dữ liệu auto_reply_rules, reply_templates và google_reviews.
 * Hỗ trợ fallback in-memory trong chế độ SmokeTestMode / unit test.
 */
@Repository
public class AutoReplyRepository {

	private final Db db;
	private final boolean smokeMode;

	private final Map<String, RuleRow> ruleStore = new ConcurrentHashMap<>();
	private final List<TemplateRow> templateStore = new ArrayList<>();
	private final List<PendingReviewRow> reviewStore = new ArrayList<>();
	private final List<Map<String, Object>> repliedLogStore = new ArrayList<>();

	public AutoReplyRepository() {
		this(null, true);
	}

	@Autowired
	public AutoReplyRepository(Db db, @Autowired(required = false) SmokeTestMode smokeTestMode) {
		this(db, smokeTestMode != null && smokeTestMode.isEnabled());
	}

	AutoReplyRepository(Db db, boolean smokeMode) {
		this.db = db;
		this.smokeMode = smokeMode || db == null || !db.isEnabled();
	}

	public Optional<RuleRow> findRule(UUID businessId, UUID branchId) {
		if (businessId == null) {
			return Optional.empty();
		}
		if (smokeMode) {
			return Optional.ofNullable(ruleStore.get(scopeKey(businessId, branchId)));
		}
		try {
			if (branchId != null) {
				return db.one(db.service(), RuleRow.class, """
						select id, business_id, branch_id, is_enabled, target_rating, rating_only,
						       min_delay_minutes, max_delay_minutes, template_ids, updated_at
						from auto_reply_rules
						where business_id = ? and branch_id = ?
						limit 1
						""", businessId, branchId);
			}
			return db.one(db.service(), RuleRow.class, """
					select id, business_id, branch_id, is_enabled, target_rating, rating_only,
					       min_delay_minutes, max_delay_minutes, template_ids, updated_at
					from auto_reply_rules
					where business_id = ? and branch_id is null
					limit 1
					""", businessId);
		}
		catch (DatabaseException ex) {
			return Optional.empty();
		}
	}

	/** Quy tắc đang bật của mọi cơ sở; quy tắc riêng của chi nhánh đứng trước quy tắc toàn cơ sở. */
	public List<RuleRow> findEnabledRules() {
		if (smokeMode) {
			return ruleStore.values().stream().filter(RuleRow::isEnabled).toList();
		}
		return db.list(db.service(), RuleRow.class, """
				select id, business_id, branch_id, is_enabled, target_rating, rating_only,
				       min_delay_minutes, max_delay_minutes, template_ids, updated_at
				from auto_reply_rules
				where is_enabled = true
				order by branch_id nulls last
				""");
	}

	public RuleRow saveRule(RuleRow row, UUID actorUserId) {
		if (smokeMode) {
			ruleStore.put(scopeKey(row.businessId(), row.branchId()), row);
			return row;
		}
		try {
			Optional<RuleRow> existing = findRule(row.businessId(), row.branchId());
			Map<String, Object> values = new LinkedHashMap<>();
			values.put("is_enabled", row.isEnabled());
			values.put("target_rating", row.targetRating());
			values.put("rating_only", row.ratingOnly());
			values.put("min_delay_minutes", row.minDelayMinutes());
			values.put("max_delay_minutes", row.maxDelayMinutes());
			values.put("template_ids", row.templateIds() == null ? List.of() : row.templateIds());
			values.put("updated_by_user_id", actorUserId);
			values.put("updated_at", row.updatedAt().toString());
			if (existing.isPresent()) {
				return db.updateColumnsReturning(db.service(), RuleRow.class, "auto_reply_rules", values, "id = ?",
						existing.get().id())
					.stream()
					.findFirst()
					.orElse(row);
			}
			values.put("id", row.id());
			values.put("business_id", row.businessId());
			values.put("branch_id", row.branchId());
			return db.insertReturning(db.service(), RuleRow.class, "auto_reply_rules", values).orElse(row);
		}
		catch (DatabaseException ex) {
			ruleStore.put(scopeKey(row.businessId(), row.branchId()), row);
			return row;
		}
	}

	public List<TemplateRow> findActiveTemplates(UUID businessId) {
		if (smokeMode) {
			synchronized (templateStore) {
				return templateStore.stream()
					.filter(t -> t.businessId() == null || businessId.equals(t.businessId()))
					.toList();
			}
		}
		try {
			return db.list(db.service(), TemplateRow.class, """
					select id, business_id, content, coalesce(usage, type, 'THANK_YOU') as usage
					from reply_templates
					where (business_id is null or business_id = ?)
					  and coalesce(is_active, true) = true
					order by business_id nulls last, id asc
					""", businessId);
		}
		catch (DatabaseException ex) {
			return List.of();
		}
	}

	public List<PendingReviewRow> findPendingReviews(UUID businessId, UUID branchId) {
		if (smokeMode) {
			synchronized (reviewStore) {
				return reviewStore.stream()
					.filter(r -> businessId.equals(r.businessId()))
					.filter(r -> branchId == null || branchId.equals(r.branchId()))
					.filter(r -> "PENDING".equalsIgnoreCase(r.replyStatus()))
					.toList();
			}
		}
		try {
			if (branchId != null) {
				return db.list(db.service(), PendingReviewRow.class, """
						select id, business_id, branch_id, coalesce(reviewer_name, author, 'Khách hàng') as reviewer_name,
						       rating, coalesce(comment, content) as content, review_time, reply_status
						from google_reviews
						where business_id = ? and branch_id = ? and upper(coalesce(reply_status, 'PENDING')) = 'PENDING'
						order by review_time asc
						limit 100
						""", businessId, branchId);
			}
			return db.list(db.service(), PendingReviewRow.class, """
					select id, business_id, branch_id, coalesce(reviewer_name, author, 'Khách hàng') as reviewer_name,
					       rating, coalesce(comment, content) as content, review_time, reply_status
					from google_reviews
					where business_id = ? and upper(coalesce(reply_status, 'PENDING')) = 'PENDING'
					order by review_time asc
					limit 100
					""", businessId);
		}
		catch (DatabaseException ex) {
			return List.of();
		}
	}

	public void recordReply(UUID reviewId, UUID templateId, String replyContent, UUID actorUserId, Instant repliedAt) {
		if (smokeMode) {
			synchronized (reviewStore) {
				for (int i = 0; i < reviewStore.size(); i++) {
					PendingReviewRow r = reviewStore.get(i);
					if (reviewId.equals(r.id())) {
						reviewStore.set(i, new PendingReviewRow(r.id(), r.businessId(), r.branchId(),
								r.reviewerName(), r.rating(), r.content(), r.reviewTime(), "REPLIED"));
					}
				}
			}
			synchronized (repliedLogStore) {
				repliedLogStore.add(Map.of("reviewId", reviewId, "templateId", templateId, "content", replyContent));
			}
			return;
		}
		Map<String, Object> replyValues = new LinkedHashMap<>();
		replyValues.put("google_review_id", reviewId);
		replyValues.put("review_id", reviewId);
		replyValues.put("template_id", templateId);
		replyValues.put("content", replyContent);
		replyValues.put("reply_text", replyContent);
		replyValues.put("replied_by", "AUTO_REPLY_5STAR");
		replyValues.put("replied_by_user_id", actorUserId);
		replyValues.put("sync_status", "QUEUED_LOCAL");
		replyValues.put("replied_at", repliedAt.toString());
		db.insert(db.service(), "review_replies", replyValues);
		db.updateColumns(db.service(), "google_reviews", Map.of("reply_status", "REPLIED"), "id = ?", reviewId);
	}

	private static String scopeKey(UUID businessId, UUID branchId) {
		return businessId + ":" + (branchId == null ? "ALL" : branchId);
	}

	void addTemplateForTest(TemplateRow t) {
		synchronized (templateStore) {
			templateStore.add(t);
		}
	}

	void addReviewForTest(PendingReviewRow r) {
		synchronized (reviewStore) {
			reviewStore.add(r);
		}
	}

	List<Map<String, Object>> repliedLogsForTest() {
		synchronized (repliedLogStore) {
			return List.copyOf(repliedLogStore);
		}
	}

	void clearForTest() {
		ruleStore.clear();
		synchronized (templateStore) {
			templateStore.clear();
		}
		synchronized (reviewStore) {
			reviewStore.clear();
		}
		synchronized (repliedLogStore) {
			repliedLogStore.clear();
		}
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record RuleRow(
			UUID id,
			@JsonAlias("business_id") UUID businessId,
			@JsonAlias("branch_id") UUID branchId,
			@JsonAlias("is_enabled") boolean isEnabled,
			@JsonAlias("target_rating") int targetRating,
			@JsonAlias("rating_only") boolean ratingOnly,
			@JsonAlias("min_delay_minutes") int minDelayMinutes,
			@JsonAlias("max_delay_minutes") int maxDelayMinutes,
			@JsonAlias("template_ids") List<UUID> templateIds,
			@JsonAlias("updated_at") Instant updatedAt) {
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record TemplateRow(
			UUID id,
			@JsonAlias("business_id") UUID businessId,
			String content,
			String usage) {
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record PendingReviewRow(
			UUID id,
			@JsonAlias("business_id") UUID businessId,
			@JsonAlias("branch_id") UUID branchId,
			@JsonAlias("reviewer_name") String reviewerName,
			int rating,
			String content,
			@JsonAlias("review_time") Instant reviewTime,
			@JsonAlias("reply_status") String replyStatus) {
	}
}
