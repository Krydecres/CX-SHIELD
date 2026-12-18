package com.cxshield.backend.review.widget;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.stereotype.Repository;

import com.cxshield.backend.db.Db;
import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@Repository
public class ReviewWidgetRepository {
	private final Db db;
	private final Map<UUID, WidgetRow> smokeWidgets = new ConcurrentHashMap<>();

	public ReviewWidgetRepository(Db db) {
		this.db = db;
	}

	public List<WidgetRow> findByBusiness(UUID businessId) {
		if (!db.isEnabled()) return smokeWidgets.values().stream()
			.filter(row -> businessId.equals(row.businessId())).toList();
		return db.list(db.service(), WidgetRow.class,
				"select * from review_widgets where business_id = ? order by created_at desc", businessId);
	}

	public Optional<WidgetRow> findById(UUID businessId, UUID id) {
		if (!db.isEnabled()) return Optional.ofNullable(smokeWidgets.get(id))
			.filter(row -> businessId.equals(row.businessId()));
		return db.one(db.service(), WidgetRow.class,
				"select * from review_widgets where business_id = ? and id = ?", businessId, id);
	}

	public Optional<WidgetRow> findByToken(String token) {
		if (!db.isEnabled()) return smokeWidgets.values().stream()
			.filter(row -> token.equals(row.embedToken())).findFirst();
		return db.one(db.service(), WidgetRow.class,
				"select * from review_widgets where embed_token = ?", token);
	}

	public WidgetRow insert(WidgetRow row) {
		if (!db.isEnabled()) {
			smokeWidgets.put(row.id(), row);
			return row;
		}
		Map<String, Object> values = new LinkedHashMap<>();
		values.put("id", row.id());
		values.put("business_id", row.businessId());
		values.put("branch_id", row.branchId());
		values.put("layout", row.layout());
		values.put("min_rating", row.minRating());
		values.put("embed_token", row.embedToken());
		return db.insertReturning(db.service(), WidgetRow.class, "review_widgets", values).orElse(row);
	}

	public Optional<WidgetRow> update(UUID businessId, UUID id, String layout, int minRating, UUID branchId) {
		if (!db.isEnabled()) {
			WidgetRow current = smokeWidgets.get(id);
			if (current == null || !businessId.equals(current.businessId())) return Optional.empty();
			WidgetRow updated = new WidgetRow(id, businessId, branchId, layout, minRating, current.embedToken(),
					current.createdAt(), OffsetDateTime.now());
			smokeWidgets.put(id, updated);
			return Optional.of(updated);
		}
		return db.one(db.service(), WidgetRow.class, "update review_widgets set branch_id = ?, layout = ?::widget_layout, "
				+ "min_rating = ?, updated_at = now() where business_id = ? and id = ? returning *",
				branchId, layout, minRating, businessId, id);
	}

	public boolean delete(UUID businessId, UUID id) {
		if (!db.isEnabled()) {
			WidgetRow row = smokeWidgets.get(id);
			return row != null && businessId.equals(row.businessId()) && smokeWidgets.remove(id, row);
		}
		return db.update(db.service(), "delete from review_widgets where business_id = ? and id = ?", businessId, id) > 0;
	}

	public List<ReviewRow> findPublicReviews(WidgetRow widget) {
		if (!db.isEnabled()) return List.of();
		return db.list(db.service(), ReviewRow.class, """
				select author, reviewer_name, rating, coalesce(content, comment, '') as content, review_time
				from google_reviews
				where business_id = ? and (?::uuid is null or branch_id = ?)
				  and rating >= ?
				order by review_time desc
				limit 12
				""", widget.businessId(), widget.branchId(), widget.branchId(), widget.minRating());
	}

	public Optional<String> businessName(UUID businessId) {
		if (!db.isEnabled()) return Optional.of("CX-SHIELD");
		return db.one(db.service(), BusinessName.class,
				"select coalesce(display_name, brand_name) as name from businesses where id = ? and status = 'ACTIVE'", businessId)
			.map(BusinessName::name);
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record WidgetRow(UUID id, @JsonAlias("business_id") UUID businessId,
			@JsonAlias("branch_id") UUID branchId, String layout, @JsonAlias("min_rating") Integer minRating,
			@JsonAlias("embed_token") String embedToken, @JsonAlias("created_at") OffsetDateTime createdAt,
			@JsonAlias("updated_at") OffsetDateTime updatedAt) { }

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record ReviewRow(String author, @JsonAlias("reviewer_name") String reviewerName, Integer rating,
			String content, @JsonAlias("review_time") OffsetDateTime reviewTime) { }

	@JsonIgnoreProperties(ignoreUnknown = true)
	private record BusinessName(String name) { }
}
