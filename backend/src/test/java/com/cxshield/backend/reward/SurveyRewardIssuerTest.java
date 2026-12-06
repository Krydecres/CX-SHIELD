package com.cxshield.backend.reward;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.cxshield.backend.entity.SurveySession;
import com.cxshield.backend.reward.SurveyRewardRepository.SurveyRewardResult;
import com.cxshield.backend.reward.dto.RewardAwardDto;

class SurveyRewardIssuerTest {

	@Test
	void issuesRewardWithStableVoucherIdAndGeneratedCode() {
		UUID sessionId = UUID.randomUUID();
		UUID rewardId = UUID.randomUUID();
		UUID voucherId = UUID.nameUUIDFromBytes(
				("cxshield-survey-voucher:" + sessionId).getBytes(StandardCharsets.UTF_8));
		OffsetDateTime expiresAt = OffsetDateTime.parse("2027-01-31T23:59:59Z");
		SurveyRewardRepository repository = mock(SurveyRewardRepository.class);
		when(repository.issue(eq(sessionId), any(UUID.class), eq(voucherId),
				argThat(code -> code.matches("[ABCDEFGHJKLMNPQRSTUVWXYZ23456789]{10}"))))
			.thenReturn(Optional.of(new SurveyRewardResult(true, rewardId, "Tặng món", "VOUCHER_FREE_ITEM", 1,
					"Áp dụng tại cửa hàng", expiresAt, "ABCDEF2345")));

		SurveySession session = new SurveySession();
		session.setId(sessionId);
		Optional<RewardAwardDto> result = new SurveyRewardIssuer(repository).award(session);

		assertThat(result).contains(new RewardAwardDto(rewardId, "Tặng món", "VOUCHER_FREE_ITEM", 1,
				"Áp dụng tại cửa hàng", expiresAt, "ABCDEF2345"));
		verify(repository).issue(eq(sessionId), any(UUID.class), eq(voucherId),
				argThat(code -> code.matches("[ABCDEFGHJKLMNPQRSTUVWXYZ23456789]{10}")));
	}

	@Test
	void returnsEmptyWhenRewardCannotBeIssued() {
		UUID sessionId = UUID.randomUUID();
		SurveyRewardRepository repository = mock(SurveyRewardRepository.class);
		when(repository.issue(eq(sessionId), any(UUID.class), any(UUID.class), any(String.class)))
			.thenReturn(Optional.of(new SurveyRewardResult(false, null, null, null, 0, null, null, null)));

		SurveySession session = new SurveySession();
		session.setId(sessionId);

		assertThat(new SurveyRewardIssuer(repository).award(session)).isEmpty();
	}

}
