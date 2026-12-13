package com.cxshield.backend.alert;

import java.time.OffsetDateTime;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Repository;

import com.cxshield.backend.db.Db;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Bảng alert_channels và alert_rules, gọi bằng token của người đang đăng nhập nên RLS giới hạn quyền.
 */
@Repository
public class AlertChannelRepository {

	static final String CHANNEL_SELECT = "select id, business_id, branch_id, type, bot_token, chat_id, webhook_url, "
			+ "email, is_enabled, last_tested_at from alert_channels";

	static final String RULE_SELECT = "select id, business_id, branch_id, threshold_star, threshold_count, "
			+ "time_window_minutes, satisfaction_threshold, is_enabled from alert_rules";

	private final Db db;

	public AlertChannelRepository(Db db) {
		this.db = db;
	}

	public List<AlertChannelRow> findChannels(String token, UUID branchId) {
		return db.list(db.user(token), AlertChannelRow.class, CHANNEL_SELECT + " where branch_id = ?", branchId);
	}

	public Optional<AlertChannelRow> findChannel(String token, UUID branchId, AlertChannelType type) {
		return db.one(db.user(token), AlertChannelRow.class, CHANNEL_SELECT + " where branch_id = ? and type = ?",
				branchId, type.name());
	}

	public Optional<AlertChannelRow> insertChannel(String token, Map<String, Object> values) {
		return db.insertReturning(db.user(token), AlertChannelRow.class, "alert_channels", values);
	}

	/**
	 * Trả về rỗng khi RLS không cho cập nhật (UPDATE không báo lỗi mà chỉ sửa 0 dòng).
	 */
	public Optional<AlertChannelRow> updateChannel(String token, UUID id, Map<String, Object> values) {
		return db.updateColumnsReturning(db.user(token), AlertChannelRow.class, "alert_channels", values, "id = ?", id)
			.stream()
			.findFirst();
	}

	public Optional<AlertRuleRow> findLowRatingRule(String token, UUID branchId) {
		return db.one(db.user(token), AlertRuleRow.class,
				RULE_SELECT + " where branch_id = ? and rule_type = 'LOW_RATING' limit 1", branchId);
	}

	public Optional<AlertRuleRow> insertAlertRule(String token, Map<String, Object> values) {
		return db.insertReturning(db.user(token), AlertRuleRow.class, "alert_rules", values);
	}

	public Optional<AlertRuleRow> updateAlertRule(String token, UUID id, Map<String, Object> values) {
		return db.updateColumnsReturning(db.user(token), AlertRuleRow.class, "alert_rules", values, "id = ?", id)
			.stream()
			.findFirst();
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record AlertChannelRow(UUID id, @JsonProperty("business_id") UUID businessId,
			@JsonProperty("branch_id") UUID branchId, AlertChannelType type, @JsonProperty("bot_token") String botToken,
			@JsonProperty("chat_id") String chatId, @JsonProperty("webhook_url") String webhookUrl, String email,
			@JsonProperty("is_enabled") boolean enabled, @JsonProperty("last_tested_at") OffsetDateTime lastTestedAt) {

		/**
		 * Không in Bot Token và Webhook URL khi record bị ghi ra log.
		 */
		@Override
		public String toString() {
			return "AlertChannelRow[id=" + id + ", type=" + type + ", enabled=" + enabled + "]";
		}

	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record AlertRuleRow(
			UUID id,
			@JsonProperty("threshold_star") Integer thresholdStar,
			@JsonProperty("is_enabled") boolean enabled,
			@JsonProperty("business_id") UUID businessId,
			@JsonProperty("branch_id") UUID branchId,
			@JsonProperty("threshold_count") Integer thresholdCount,
			@JsonProperty("time_window_minutes") Integer timeWindowMinutes,
			@JsonProperty("satisfaction_threshold") BigDecimal satisfactionThreshold) {

		public AlertRuleRow(UUID id, Integer thresholdStar, boolean enabled) {
			this(id, thresholdStar, enabled, null, null, null, null, null);
		}

		public AlertRuleRow(UUID id, Integer thresholdStar, boolean enabled, Integer thresholdCount,
				Integer timeWindowMinutes, BigDecimal satisfactionThreshold) {
			this(id, thresholdStar, enabled, null, null, thresholdCount, timeWindowMinutes, satisfactionThreshold);
		}
	}

}
