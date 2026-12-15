package com.cxshield.backend.common;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;

import com.cxshield.backend.reward.RewardType;
import com.fasterxml.jackson.databind.exc.InvalidFormatException;

/** SCRUM-564: lỗi Jackson deserialize enum RewardType phải map 422 INVALID_REWARD_TYPE, không phải 400 chung. */
class GlobalExceptionHandlerRewardTypeTest {

	private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

	@Test
	void rewardTypeBindingFailureMapsTo422InvalidRewardType() {
		InvalidFormatException cause = new InvalidFormatException(null,
				"Cannot deserialize value of type `RewardType` from String \"FREE\"", "FREE", RewardType.class);
		HttpMessageNotReadableException ex = new HttpMessageNotReadableException("JSON parse error", cause, null);

		ResponseEntity<ApiErrorResponse> response = handler.handleBadInput(ex);

		assertThat(response.getStatusCode().value()).isEqualTo(422);
		assertThat(response.getBody()).isNotNull();
		assertThat(response.getBody().code()).isEqualTo("INVALID_REWARD_TYPE");
	}

	@Test
	void unrelatedBadInputStays400() {
		ResponseEntity<ApiErrorResponse> response = handler.handleBadInput(
				new HttpMessageNotReadableException("JSON parse error", null));

		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
		assertThat(response.getBody().code()).isEqualTo("BAD_REQUEST");
	}
}
