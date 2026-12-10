package com.cxshield.backend.reward;

import java.time.OffsetDateTime;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Repository;

import com.cxshield.backend.supabase.SupabaseAdminClient;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@Repository
public class SurveyRewardRepository {

	private final SupabaseAdminClient supabase;

	public SurveyRewardRepository(SupabaseAdminClient supabase) {
		this.supabase = supabase;
	}

	public Optional<SurveyRewardResult> issue(UUID sessionId, UUID customerId, UUID voucherId, String voucherCode) {
		// Smoke test không có Supabase thật: bỏ qua phát quà, luồng đánh giá vẫn tiếp tục.
		if (supabase == null || !supabase.isEnabled()) {
			return Optional.empty();
		}
		SurveyRewardResult result = supabase.rpc("issue_survey_reward",
				Map.of("p_session_id", sessionId, "p_customer_id", customerId, "p_voucher_id", voucherId,
						"p_voucher_code", voucherCode),
				SurveyRewardResult.class);
		return Optional.ofNullable(result);
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record SurveyRewardResult(boolean issued, UUID rewardId, String name, String type, Long value, String conditions,
			OffsetDateTime expiresAt, String voucherCode) {
	}

}