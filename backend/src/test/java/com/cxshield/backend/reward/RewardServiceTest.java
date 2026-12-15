package com.cxshield.backend.reward;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.OffsetDateTime;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import com.cxshield.backend.common.ApiException;
import com.cxshield.backend.reward.RewardRepository.RewardRow;
import com.cxshield.backend.reward.dto.RewardDtos.RewardResponse;
import com.cxshield.backend.reward.dto.RewardDtos.SaveRewardRequest;

class RewardServiceTest {

	private static final String TOKEN = "token";
	private static final UUID BUSINESS_ID = UUID.randomUUID();
	private static final UUID REWARD_ID = UUID.randomUUID();
	private static final OffsetDateTime EXPIRY = OffsetDateTime.parse("2027-01-31T23:59:59Z");

	private RewardRepository repository;
	private RewardService service;

	@BeforeEach
	void setUp() {
		repository = mock(RewardRepository.class);
		service = new RewardService(repository);
		when(repository.findByBusiness(TOKEN, BUSINESS_ID)).thenReturn(java.util.List.of());
	}

	@Test
	void createsRewardWithAllConfiguredFieldsAndDefaultPointsCost() {
		when(repository.insert(eq(TOKEN), anyMap())).thenAnswer(invocation -> Optional.of(row(invocation.getArgument(1))));

		RewardResponse created = service.create(TOKEN, BUSINESS_ID,
				new SaveRewardRequest("  Voucher  ", "  DISCOUNT_PERCENT  ", 25L, 20, EXPIRY, "  Dùng tại cửa hàng  ", null));

		assertThat(created.name()).isEqualTo("Voucher");
		assertThat(created.type()).isEqualTo("DISCOUNT_PERCENT");
		assertThat(created.value()).isEqualTo(25L);
		assertThat(created.quantityLimit()).isEqualTo(20);
		assertThat(created.expiresAt()).isEqualTo(EXPIRY);
		assertThat(created.conditions()).isEqualTo("Dùng tại cửa hàng");
		assertThat(created.pointsCost()).isZero();

		@SuppressWarnings("unchecked")
		ArgumentCaptor<Map<String, Object>> values = ArgumentCaptor.forClass(Map.class);
		verify(repository).insert(eq(TOKEN), values.capture());
		assertThat(values.getValue()).containsEntry("business_id", BUSINESS_ID)
			.containsEntry("name", "Voucher")
		.containsEntry("type", "DISCOUNT_PERCENT")
			.containsEntry("points_cost", 0);
	}

	@Test
	void updateFiltersByBusinessAndRewardAndClearsOptionalFields() {
		when(repository.update(eq(TOKEN), eq(BUSINESS_ID), eq(REWARD_ID), anyMap()))
			.thenAnswer(invocation -> Optional.of(row(invocation.getArgument(3))));

		RewardResponse updated = service.update(TOKEN, BUSINESS_ID, REWARD_ID,
				new SaveRewardRequest("Voucher", "DISCOUNT_AMOUNT", 100L, null, null, null, 2));

		assertThat(updated.quantityLimit()).isNull();
		assertThat(updated.expiresAt()).isNull();
		assertThat(updated.conditions()).isNull();
		verify(repository).update(eq(TOKEN), eq(BUSINESS_ID), eq(REWARD_ID), anyMap());
	}

	@Test
	void updateReturnsNotFoundWhenNoRewardMatchesBusiness() {
		when(repository.update(eq(TOKEN), eq(BUSINESS_ID), eq(REWARD_ID), anyMap())).thenReturn(Optional.empty());

		assertThatThrownBy(() -> service.update(TOKEN, BUSINESS_ID, REWARD_ID,
				new SaveRewardRequest("Voucher", "DISCOUNT_AMOUNT", 100L, null, null, null, null)))
			.isInstanceOfSatisfying(ApiException.class, ex -> assertThat(ex.getCode()).isEqualTo("REWARD_NOT_FOUND"));
	}

	@Test
	void rejectsASecondRewardForTheBusiness() {
		when(repository.findByBusiness(TOKEN, BUSINESS_ID))
			.thenReturn(java.util.List.of(row(Map.of("business_id", BUSINESS_ID, "name", "Existing", "type", "DISCOUNT_AMOUNT",
					"value", 100, "points_cost", 0))));

		assertThatThrownBy(() -> service.create(TOKEN, BUSINESS_ID,
				new SaveRewardRequest("Another", "DISCOUNT_AMOUNT", 200L, null, null, null, null)))
			.isInstanceOfSatisfying(ApiException.class, ex -> assertThat(ex.getCode()).isEqualTo("REWARD_ALREADY_CONFIGURED"));
	}

	@Test
	void rejectsPercentageOverOneHundred() {
		assertThatThrownBy(() -> service.create(TOKEN, BUSINESS_ID,
				new SaveRewardRequest("Voucher", "DISCOUNT_PERCENT", 101L, null, null, null, null)))
			.isInstanceOfSatisfying(ApiException.class, ex -> assertThat(ex.getCode()).isEqualTo("INVALID_REWARD_VALUE"));
	}

	// SCRUM-564: type null/blank/không hợp lệ đều phải là 422 INVALID_REWARD_TYPE
	// (không NPE 500, không 400 VALIDATION_ERROR) — DTO không còn @NotBlank trên type.
	@Test
	void rejectsNullRewardTypeAsUnprocessable() {
		assertThatThrownBy(() -> service.create(TOKEN, BUSINESS_ID,
				new SaveRewardRequest("Voucher", null, 10L, null, null, null, null)))
			.isInstanceOfSatisfying(ApiException.class, ex -> {
				assertThat(ex.getCode()).isEqualTo("INVALID_REWARD_TYPE");
				assertThat(ex.getStatus().value()).isEqualTo(422);
			});
	}

	@Test
	void rejectsBlankRewardTypeAsUnprocessable() {
		assertThatThrownBy(() -> service.create(TOKEN, BUSINESS_ID,
				new SaveRewardRequest("Voucher", "  ", 10L, null, null, null, null)))
			.isInstanceOfSatisfying(ApiException.class, ex -> {
				assertThat(ex.getCode()).isEqualTo("INVALID_REWARD_TYPE");
				assertThat(ex.getStatus().value()).isEqualTo(422);
			});
	}

	@Test
	void rejectsUnknownRewardTypeAsUnprocessable() {
		assertThatThrownBy(() -> service.create(TOKEN, BUSINESS_ID,
				new SaveRewardRequest("Voucher", "INVALID", 10L, null, null, null, null)))
			.isInstanceOfSatisfying(ApiException.class, ex -> {
				assertThat(ex.getCode()).isEqualTo("INVALID_REWARD_TYPE");
				assertThat(ex.getStatus().value()).isEqualTo(422);
			});
	}

	private static RewardRow row(Map<String, Object> values) {
		return new RewardRow(REWARD_ID, (UUID) values.get("business_id"), (String) values.get("name"),
				(String) values.get("type"), ((Number) values.get("value")).longValue(),
				(Integer) values.get("quantity_limit"), (OffsetDateTime) values.get("expires_at"),
				(String) values.get("conditions"), (Integer) values.get("points_cost"), null, null);
	}

}
