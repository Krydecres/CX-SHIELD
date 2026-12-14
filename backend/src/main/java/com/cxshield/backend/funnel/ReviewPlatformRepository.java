package com.cxshield.backend.funnel;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Repository;

import com.cxshield.backend.db.Db;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Bảng review_platforms (phân hệ 1), dùng cho cấu hình Google Place ID của chi nhánh.
 */
@Repository
public class ReviewPlatformRepository {

	public static final String GOOGLE = "GOOGLE";

	private static final String SELECT = "select id, business_id, branch_id, platform_name, google_place_id, "
			+ "review_direct_url, place_name, place_address, connection_status, routing_weight_percent, is_active, "
			+ "updated_at from review_platforms";

	private final Db db;

	public ReviewPlatformRepository(Db db) {
		this.db = db;
	}

	public List<ReviewPlatformRow> findAllByBranchId(String token, UUID branchId) {
		return db.list(db.user(token), ReviewPlatformRow.class, SELECT + " where branch_id = ? order by created_at",
				branchId);
	}

	public Optional<ReviewPlatformRow> findGoogle(String token, UUID branchId) {
		return db.one(db.user(token), ReviewPlatformRow.class,
				SELECT + " where branch_id = ? and platform_name = ? order by created_at limit 1", branchId, GOOGLE);
	}

	public Optional<ReviewPlatformRow> insert(String token, Map<String, Object> values) {
		return db.insertReturning(db.user(token), ReviewPlatformRow.class, "review_platforms", values);
	}

	/**
	 * Trả về rỗng khi RLS không cho cập nhật (UPDATE không báo lỗi mà chỉ sửa 0 dòng).
	 */
	public Optional<ReviewPlatformRow> update(String token, UUID id, Map<String, Object> values) {
		return db.updateColumnsReturning(db.user(token), ReviewPlatformRow.class, "review_platforms", values, "id = ?", id)
			.stream()
			.findFirst();
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record ReviewPlatformRow(UUID id, @JsonProperty("business_id") UUID businessId,
			@JsonProperty("branch_id") UUID branchId, @JsonProperty("platform_name") String platformName,
			@JsonProperty("google_place_id") String googlePlaceId,
			@JsonProperty("review_direct_url") String reviewDirectUrl, @JsonProperty("place_name") String placeName,
			@JsonProperty("place_address") String placeAddress,
			@JsonProperty("connection_status") String connectionStatus,
			@JsonProperty("routing_weight_percent") BigDecimal routingWeightPercent,
			@JsonProperty("is_active") Boolean isActive,
			@JsonProperty("updated_at") OffsetDateTime updatedAt) {
		public ReviewPlatformRow(UUID id, UUID businessId, UUID branchId, String platformName,
				String googlePlaceId, String reviewDirectUrl, String placeName, String placeAddress,
				String connectionStatus, Boolean isActive, OffsetDateTime updatedAt) {
			this(id, businessId, branchId, platformName, googlePlaceId, reviewDirectUrl, placeName, placeAddress,
					connectionStatus, new BigDecimal("100.00"), isActive, updatedAt);
		}
	}

}
