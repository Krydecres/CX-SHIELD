package com.cxshield.backend.reward;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

import com.cxshield.backend.common.ApiException;

/** SCRUM-564: RewardType.parse phải null-safe và báo 422 INVALID_REWARD_TYPE thay vì NPE/500. */
class RewardTypeTest {

	@Test
	void parseNullThrowsUnprocessableInsteadOfNpe() {
		assertThatThrownBy(() -> RewardType.parse(null))
			.isInstanceOfSatisfying(ApiException.class, ex -> {
				assertThat(ex.getCode()).isEqualTo("INVALID_REWARD_TYPE");
				assertThat(ex.getStatus().value()).isEqualTo(422);
			});
	}

	@Test
	void parseBlankThrowsUnprocessable() {
		assertThatThrownBy(() -> RewardType.parse("   "))
			.isInstanceOfSatisfying(ApiException.class, ex -> {
				assertThat(ex.getCode()).isEqualTo("INVALID_REWARD_TYPE");
				assertThat(ex.getStatus().value()).isEqualTo(422);
			});
	}

	@Test
	void parseUnknownThrowsUnprocessable() {
		assertThatThrownBy(() -> RewardType.parse("BUY_ONE_GET_ONE"))
			.isInstanceOfSatisfying(ApiException.class, ex -> {
				assertThat(ex.getCode()).isEqualTo("INVALID_REWARD_TYPE");
				assertThat(ex.getStatus().value()).isEqualTo(422);
			});
	}

	@Test
	void parseAcceptsCaseAndWhitespaceVariants() {
		assertThat(RewardType.parse(" free_item ")).isEqualTo(RewardType.FREE_ITEM);
		assertThat(RewardType.parse("DISCOUNT_PERCENT")).isEqualTo(RewardType.DISCOUNT_PERCENT);
	}
}
