package com.cxshield.backend.alert;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import com.cxshield.backend.account.AccountRepository;
import com.cxshield.backend.account.AccountRepository.BranchRow;
import com.cxshield.backend.alert.AlertChannelRepository.AlertRuleRow;
import com.cxshield.backend.alert.dto.AlertRuleDtos.SaveCrisisRuleRequest;

class AlertRuleServiceTest {

	private static final String TOKEN = "access-token";
	private static final UUID BRANCH_ID = UUID.randomUUID();
	private static final UUID BUSINESS_ID = UUID.randomUUID();
	private static final UUID RULE_ID = UUID.randomUUID();

	private AccountRepository accountRepository;
	private AlertChannelRepository alertChannelRepository;
	private AlertRuleService service;

	@BeforeEach
	void setUp() {
		accountRepository = mock(AccountRepository.class);
		alertChannelRepository = mock(AlertChannelRepository.class);
		service = new AlertRuleService(accountRepository, alertChannelRepository);
		when(accountRepository.findBranch(TOKEN, BRANCH_ID)).thenReturn(Optional.of(
				new BranchRow(BRANCH_ID, BUSINESS_ID, "BR-1", "Maison Q1", null, null, "ACTIVE", null)));
		when(alertChannelRepository.findLowRatingRule(TOKEN, BRANCH_ID)).thenReturn(Optional.empty());
		when(alertChannelRepository.insertAlertRule(eq(TOKEN), anyMap())).thenAnswer(invocation -> {
			Map<String, Object> values = invocation.getArgument(1);
			return Optional.of(new AlertRuleRow(RULE_ID, (Integer) values.get("threshold_star"),
					(Boolean) values.get("is_enabled"), (Integer) values.get("threshold_count"),
					(Integer) values.get("time_window_minutes"), (BigDecimal) values.get("satisfaction_threshold")));
		});
		when(alertChannelRepository.updateAlertRule(eq(TOKEN), eq(RULE_ID), anyMap())).thenAnswer(invocation -> {
			Map<String, Object> values = invocation.getArgument(2);
			return Optional.of(new AlertRuleRow(RULE_ID, (Integer) values.get("threshold_star"),
					(Boolean) values.get("is_enabled"), (Integer) values.get("threshold_count"),
					(Integer) values.get("time_window_minutes"), (BigDecimal) values.get("satisfaction_threshold")));
		});
	}

	@Test
	void defaultsToThreeOneStarReviewsInThirtyMinutesAndSeventyPercent() {
		assertThat(service.get(TOKEN, BRANCH_ID))
			.extracting("oneStarCount", "timeWindowMinutes", "satisfactionThreshold", "enabled")
			.containsExactly(3, 30, new BigDecimal("70"), true);
	}

	@Test
	void persistsCrisisThresholdsOnExistingLowRatingRuleWithoutChangingItsStarCutoff() {
		when(alertChannelRepository.findLowRatingRule(TOKEN, BRANCH_ID)).thenReturn(Optional.of(
				new AlertRuleRow(RULE_ID, 4, true)));

		service.save(TOKEN, BRANCH_ID, new SaveCrisisRuleRequest(5, 45, new BigDecimal("65"), false));

		ArgumentCaptor<Map<String, Object>> values = ArgumentCaptor.forClass(Map.class);
		verify(alertChannelRepository).updateAlertRule(eq(TOKEN), eq(RULE_ID), values.capture());
		assertThat(values.getValue())
			.containsEntry("threshold_star", 4)
			.containsEntry("threshold_count", 5)
			.containsEntry("time_window_minutes", 45)
			.containsEntry("satisfaction_threshold", new BigDecimal("65"))
			.containsEntry("is_enabled", false);
	}
}
