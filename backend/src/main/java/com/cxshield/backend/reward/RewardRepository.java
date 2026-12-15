package com.cxshield.backend.reward;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Repository;

import com.cxshield.backend.db.Db;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

@Repository
public class RewardRepository {

	static final String REWARD_SELECT = "select id, business_id, name, type, value, quantity_limit, expires_at, conditions, "
			+ "points_cost, max_claims_per_phone, claim_window_days, created_at, updated_at from rewards";

	private final Db db;

	public RewardRepository(Db db) {
		this.db = db;
	}

	public List<RewardRow> findByBusiness(String token, UUID businessId) {
		return db.list(db.user(token), RewardRow.class, REWARD_SELECT + " where business_id = ? order by created_at desc",
				businessId);
	}

	public Optional<RewardRow> insert(String token, Map<String, Object> values) {
		return db.insertReturning(db.user(token), RewardRow.class, "rewards", values);
	}

	public Optional<RewardRow> update(String token, UUID businessId, UUID rewardId, Map<String, Object> values) {
		return db.updateColumnsReturning(db.user(token), RewardRow.class, "rewards", values, "business_id = ? and id = ?",
				businessId, rewardId)
			.stream()
			.findFirst();
	}

	/** SCRUM-167 (E19.2): cập nhật riêng giới hạn tần suất nhận voucher theo SĐT. */
	public Optional<RewardRow> updateFrequencySettings(String token, UUID businessId, UUID rewardId,
			Map<String, Object> values) {
		return update(token, businessId, rewardId, values);
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record RewardRow(UUID id, @JsonProperty("business_id") UUID businessId, String name, String type, long value,
			@JsonProperty("quantity_limit") Integer quantityLimit, @JsonProperty("expires_at") OffsetDateTime expiresAt,
			String conditions, @JsonProperty("points_cost") Integer pointsCost,
			@JsonProperty("created_at") OffsetDateTime createdAt, @JsonProperty("updated_at") OffsetDateTime updatedAt,
			@JsonProperty("max_claims_per_phone") Integer maxClaimsPerPhone,
			@JsonProperty("claim_window_days") Integer claimWindowDays) {

		public RewardRow(UUID id, UUID businessId, String name, String type, long value, Integer quantityLimit,
				OffsetDateTime expiresAt, String conditions, Integer pointsCost, OffsetDateTime createdAt,
				OffsetDateTime updatedAt) {
			this(id, businessId, name, type, value, quantityLimit, expiresAt, conditions, pointsCost, createdAt,
					updatedAt, 1, 30);
		}
	}

}
