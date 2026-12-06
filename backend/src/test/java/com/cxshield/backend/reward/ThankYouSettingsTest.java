package com.cxshield.backend.reward;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.cxshield.backend.account.AccountRepository;
import com.cxshield.backend.account.AccountRepository.BusinessRow;
import com.cxshield.backend.account.AccountRepository.MembershipRow;
import com.cxshield.backend.account.AccountRepository.RoleRef;
import com.cxshield.backend.common.ApiException;
import com.cxshield.backend.reward.dto.RewardDtos.RewardSettingsResponse;

@SpringBootTest
@AutoConfigureMockMvc
class ThankYouSettingsTest {

	private static final UUID USER_ID = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");
	private static final UUID BUSINESS_ID = UUID.fromString("11111111-1111-1111-1111-111111111111");

	@Autowired
	private MockMvc mockMvc;

	@MockitoBean
	private ThankYouSettingsService settingsService;

	@Test
	void rejectsUnauthenticatedAndInvalidDelayRequests() throws Exception {
		mockMvc.perform(get("/api/v1/businesses/{businessId}/reward-settings", BUSINESS_ID))
			.andExpect(status().isUnauthorized());

		mockMvc.perform(put("/api/v1/businesses/{businessId}/reward-settings", BUSINESS_ID)
				.with(jwt().jwt(t -> t.subject(USER_ID.toString())))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"thankYouDelayMinutes\":-1}"))
			.andExpect(status().isBadRequest());
	}

	@Test
	void allowsOwnerToUpdateDelayMinutes() throws Exception {
		when(settingsService.updateDelayMinutes(any(), eq(USER_ID), eq(BUSINESS_ID), eq(15)))
			.thenReturn(new RewardSettingsResponse(BUSINESS_ID, 15));

		mockMvc.perform(put("/api/v1/businesses/{businessId}/reward-settings", BUSINESS_ID)
				.with(jwt().jwt(t -> t.subject(USER_ID.toString())))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"thankYouDelayMinutes\":15}"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.thankYouDelayMinutes").value(15));
	}

	@Test
	void serviceRejectsNonOwnerUpdate() {
		AccountRepository accountRepo = mock(AccountRepository.class);
		ThankYouRewardRepository rewardRepo = mock(ThankYouRewardRepository.class);
		ThankYouSettingsService service = new ThankYouSettingsService(accountRepo, rewardRepo);

		when(accountRepo.findActiveMemberships("jwt", USER_ID)).thenReturn(List.of(
				new MembershipRow(UUID.randomUUID(), BUSINESS_ID, "ACTIVE", new RoleRef("BRANCH_MANAGER"),
						new BusinessRow(BUSINESS_ID, "Brand", "Brand", "F&B", null, null, null))));

		assertThatThrownBy(() -> service.updateDelayMinutes("jwt", USER_ID, BUSINESS_ID, 15))
			.isInstanceOf(ApiException.class)
			.satisfies(ex -> assertThat(((ApiException) ex).getStatus()).isEqualTo(HttpStatus.FORBIDDEN));
	}

	@Test
	void serviceAllowsOwnerUpdate() {
		AccountRepository accountRepo = mock(AccountRepository.class);
		ThankYouRewardRepository rewardRepo = mock(ThankYouRewardRepository.class);
		ThankYouSettingsService service = new ThankYouSettingsService(accountRepo, rewardRepo);

		when(accountRepo.findActiveMemberships("jwt", USER_ID)).thenReturn(List.of(
				new MembershipRow(UUID.randomUUID(), BUSINESS_ID, "ACTIVE", new RoleRef("OWNER"),
						new BusinessRow(BUSINESS_ID, "Brand", "Brand", "F&B", null, null, null))));

		RewardSettingsResponse res = service.updateDelayMinutes("jwt", USER_ID, BUSINESS_ID, 15);

		assertThat(res.thankYouDelayMinutes()).isEqualTo(15);
		verify(accountRepo).updateBusinessProfile("jwt", BUSINESS_ID, Map.of("thank_you_delay_minutes", 15));
	}

}
