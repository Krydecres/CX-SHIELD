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
		// SCRUM-615: chỉ xóa bản ghi thuộc đúng businessId của tenant — điều kiện
		// "business_id = ?" chặt chẽ không bao giờ khớp bản ghi toàn cục
		// (business_id IS NULL) hay của cơ sở khác kể cả khi businessId là null.
		return db.update(db.service(), """
				delete from blocked_ips
				where id = ? and business_id = ?
				""", id, businessId) > 0;
	}

	// ------------------------------------------------------------------
	// SCRUM-615: tra businessId phục vụ scope của lệnh chặn IP theo cơ sở.
	// ------------------------------------------------------------------

	/** businessId của chi nhánh sở hữu mã QR (qr_codes.branch_id → branches.business_id). */
	public UUID findBusinessIdByQrCode(String qrCode) {
		if (!db.isEnabled() || qrCode == null || qrCode.isBlank()) {
			return null;
		}
		return db.one(db.service(), BusinessIdRow.class, """
				select br.business_id as business_id
				from qr_codes q
				join branches br on br.id = q.branch_id
				where q.code = ?
				limit 1
				""", qrCode.trim())
				.map(BusinessIdRow::businessId)
				.orElse(null);
	}

	/** businessId của phiên khảo sát (survey_sessions.business_id). */
	public UUID findBusinessIdBySessionId(UUID sessionId) {
		if (!db.isEnabled() || sessionId == null) {
			return null;
		}
		return db.one(db.service(), BusinessIdRow.class,
				"select business_id as business_id from survey_sessions where id = ? limit 1", sessionId)
				.map(BusinessIdRow::businessId)
				.orElse(null);
	}

	/** businessId của phản hồi đã chấm sao (survey_responses.business_id). */
	public UUID findBusinessIdByResponseId(UUID responseId) {
		if (!db.isEnabled() || responseId == null) {
			return null;
		}
		return db.one(db.service(), BusinessIdRow.class,
				"select business_id as business_id from survey_responses where id = ? limit 1", responseId)
				.map(BusinessIdRow::businessId)
				.orElse(null);
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record BusinessIdRow(@JsonProperty("business_id") UUID businessId) {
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
