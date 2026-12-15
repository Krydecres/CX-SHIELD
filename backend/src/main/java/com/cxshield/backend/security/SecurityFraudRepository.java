package com.cxshield.backend.security;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.stereotype.Repository;

import com.cxshield.backend.db.Db;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * SCRUM-166 (E19.1): truy cập bảng cấu hình rate-limit, chặn IP. Mọi truy vấn
 * đi bằng service session (service_role) — quyền OWNER/ADMIN được kiểm tra ở
 * {@link SecurityFraudService} trước khi gọi.
 */
@Repository
public class SecurityFraudRepository {

	private static final String CONFIG_SELECT =
			"select id, business_id, path_pattern, requests_per_minute, is_enabled from security_rate_limit_configs";

	private static final String BLOCK_SELECT =
			"select id, business_id, ip_address, reason, blocked_until, created_at from blocked_ips";

	private final Db db;

	public SecurityFraudRepository(Db db) {
		this.db = db;
	}

	public boolean isEnabled() {
		return db.isEnabled();
	}

	public List<RateLimitConfigRow> findConfigs() {
		if (!db.isEnabled()) {
			return List.of();
		}
		return db.list(db.service(), RateLimitConfigRow.class, CONFIG_SELECT);
	}

	/** Upsert theo (business_id, path_pattern) — dùng IS NOT DISTINCT FROM để NULL (toàn cục) vẫn khớp. */
	public void upsertConfig(UUID businessId, String pathPattern, int requestsPerMinute) {
		if (!db.isEnabled()) {
			return;
		}
		int updated = db.update(db.service(), """
				update security_rate_limit_configs
				set requests_per_minute = ?, is_enabled = true, updated_at = now()
				where business_id is not distinct from ? and path_pattern = ?
				""", requestsPerMinute, businessId, pathPattern);
		if (updated == 0) {
			Map<String, Object> values = new java.util.LinkedHashMap<>();
			values.put("business_id", businessId);
			values.put("path_pattern", pathPattern);
			values.put("requests_per_minute", requestsPerMinute);
			values.put("is_enabled", true);
			db.insert(db.service(), "security_rate_limit_configs", values);
		}
	}

	public List<BlockedIpRow> findBlockedIps(UUID businessId) {
		if (!db.isEnabled()) {
			return List.of();
		}
		return db.list(db.service(), BlockedIpRow.class,
				BLOCK_SELECT + " where business_id is not distinct from ? or business_id is null "
						+ "order by created_at desc",
				businessId);
	}

	public List<BlockedIpRow> findActiveBlocks() {
		if (!db.isEnabled()) {
			return List.of();
		}
		return db.list(db.service(), BlockedIpRow.class,
				BLOCK_SELECT + " where blocked_until is null or blocked_until > now()");
	}

	public BlockedIpRow insertBlock(Map<String, Object> values) {
		return db.insertReturning(db.service(), BlockedIpRow.class, "blocked_ips", values).orElseThrow();
	}

	public boolean deleteBlock(UUID id, UUID businessId) {
		if (!db.isEnabled()) {
			return false;
		}
		return db.update(db.service(), """
				delete from blocked_ips
				where id = ? and (business_id is not distinct from ? or business_id is null)
				""", id, businessId) > 0;
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record RateLimitConfigRow(UUID id, @JsonProperty("business_id") UUID businessId,
			@JsonProperty("path_pattern") String pathPattern,
			@JsonProperty("requests_per_minute") int requestsPerMinute,
			@JsonProperty("is_enabled") boolean enabled) {
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record BlockedIpRow(UUID id, @JsonProperty("business_id") UUID businessId,
			@JsonProperty("ip_address") String ipAddress, String reason,
			@JsonProperty("blocked_until") OffsetDateTime blockedUntil,
			@JsonProperty("created_at") OffsetDateTime createdAt) {
	}

}
