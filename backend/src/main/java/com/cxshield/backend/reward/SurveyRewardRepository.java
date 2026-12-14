package com.cxshield.backend.reward;

import java.time.OffsetDateTime;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Repository;

import com.cxshield.backend.db.Db;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@Repository
public class SurveyRewardRepository {

	private final Db db;

	public SurveyRewardRepository(Db db) {
		this.db = db;
	}

	public Optional<SurveyRewardResult> issue(UUID sessionId, UUID customerId, UUID voucherId, String voucherCode) {
		// Smoke test không có CSDL thật: bỏ qua phát quà, luồng đánh giá vẫn tiếp tục.
		if (db == null || !db.isEnabled()) {
			return Optional.empty();
		}
		SurveyRewardResult result = db.value(db.service(), SurveyRewardResult.class, """
				select to_json(issue_survey_reward(p_session_id => ?, p_customer_id => ?, p_voucher_id => ?,
				                                   p_voucher_code => ?))::text
				""", sessionId, customerId, voucherId, voucherCode);
		return Optional.ofNullable(result);
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record SurveyRewardResult(boolean issued, UUID rewardId, String name, String type, Long value, String conditions,
			OffsetDateTime expiresAt, String voucherCode) {
	}

}