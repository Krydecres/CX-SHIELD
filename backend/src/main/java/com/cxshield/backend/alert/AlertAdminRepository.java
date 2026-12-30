package com.cxshield.backend.alert;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Repository;

import com.cxshield.backend.alert.AlertChannelRepository.AlertChannelRow;
import com.cxshield.backend.alert.AlertChannelRepository.AlertRuleRow;
import com.cxshield.backend.db.Db;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/**
 * Dữ liệu cho luồng gửi cảnh báo. Khách góp ý không đăng nhập nên phải đọc và ghi bằng service role.
 */
@Repository
public class AlertAdminRepository {

	private final Db db;

	public AlertAdminRepository(Db db) {
		this.db = db;
	}

	public boolean isEnabled() {
		return db.isEnabled();
	}

	public Optional<BranchInfo> findBranch(UUID branchId) {
		return db.one(db.service(), BranchInfo.class, "select id, name, business_id from branches where id = ?", branchId);
	}

	public List<AlertChannelRow> findEnabledChannels(UUID branchId) {
		return db.list(db.service(), AlertChannelRow.class,
				AlertChannelRepository.CHANNEL_SELECT + " where branch_id = ? and is_enabled = true", branchId);
	}

	public Optional<AlertRuleRow> findLowRatingRule(UUID branchId) {
		return db.one(db.service(), AlertRuleRow.class,
				AlertChannelRepository.RULE_SELECT + " where branch_id = ? and rule_type = 'LOW_RATING' limit 1", branchId);
	}

	public List<SurveyRatingRow> findRecentRatings(UUID branchId, Instant since) {
		return db.list(db.service(), SurveyRatingRow.class, """
				select r.star_rating
				from survey_responses r
				join survey_sessions s on s.id = r.session_id
				where s.branch_id = ? and r.rated_at >= ?
				""", branchId, since);
	}

	public void insertNotification(Map<String, Object> values) {
		db.insert(db.service(), "notifications", values);
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record BranchInfo(UUID id, String name,
			@com.fasterxml.jackson.annotation.JsonProperty("business_id") UUID businessId) {
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record SurveyRatingRow(@com.fasterxml.jackson.annotation.JsonProperty("star_rating") Integer starRating) {
	}

}
