package com.cxshield.backend.reward;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import com.cxshield.backend.common.ApiException;
import com.cxshield.backend.reward.ThankYouRewardRepository.BusinessDelayRow;
import com.cxshield.backend.reward.ThankYouRewardRepository.CustomerRow;
import com.cxshield.backend.reward.ThankYouRewardRepository.OutboundMessageRow;
import com.cxshield.backend.reward.ThankYouRewardRepository.RewardRow;
import com.cxshield.backend.reward.ThankYouRewardRepository.VoucherRow;
import com.cxshield.backend.reward.ThankYouSender.SendOutcome;
import com.cxshield.backend.reward.dto.RewardDtos.ClaimRewardRequest;

/**
 * QA White-Box Test Suite — SCRUM-344 (E19.2: Gioi han voucher theo SDT).
 */
class Scrum344VoucherPhoneLimitWbTest {

	private static final UUID BIZ_ID = UUID.randomUUID();
	private static final UUID REWARD_ID = UUID.randomUUID();
	private static final UUID CUSTOMER_ID = UUID.randomUUID();
	private static final UUID VOUCHER_ID = UUID.randomUUID();

	private ThankYouRewardRepository repository;
	private ThankYouSender sender;
	private ThankYouRewardService service;

	@BeforeEach
	void setUp() {
		repository = mock(ThankYouRewardRepository.class);
		sender = mock(ThankYouSender.class);
		com.cxshield.backend.db.Db db = mock(com.cxshield.backend.db.Db.class);
		when(db.service()).thenReturn(com.cxshield.backend.db.Db.Session.SERVICE);
		service = new ThankYouRewardService(repository, sender, db);
	}

	private void stubBusinessAndReward(Integer maxClaims, Integer windowDays) {
		when(repository.findBusiness(BIZ_ID)).thenReturn(Optional.of(new BusinessDelayRow(BIZ_ID, "QA Cafe", 0)));
		when(repository.findDefaultReward(BIZ_ID))
			.thenReturn(Optional.of(new RewardRow(REWARD_ID, "Giam 20%", maxClaims, windowDays)));
	}

	@Test
	void tc01_plus84AndLocalFormatNormalizeToSameCanonicalPhone() {
		assertThat(ThankYouRewardService.normalizePhone("+84987654321")).isEqualTo("0987654321");
		assertThat(ThankYouRewardService.normalizePhone(" +84 987 654 321 ")).isEqualTo("0987654321");
		assertThat(ThankYouRewardService.normalizePhone("0987 654 321")).isEqualTo("0987654321");
	}

	@Test
	void tc02_plus84BypassBlockedWhenLocalPhoneReachedDefaultLimit() {
		stubBusinessAndReward(null, null); // fallback 1 claim / 30 days
		when(repository.findCustomerByPhone(BIZ_ID, "0987654321"))
			.thenReturn(Optional.of(new CustomerRow(CUSTOMER_ID, BIZ_ID, "0987654321")));
		when(repository.findActiveVoucher(CUSTOMER_ID, REWARD_ID)).thenReturn(Optional.empty());
		when(repository.countVouchersByPhoneInWindow(eq(BIZ_ID), eq("0987654321"), any())).thenReturn(1L);

		assertThatThrownBy(() -> service.claimReward(new ClaimRewardRequest(BIZ_ID, "+84987654321", "ZALO", null, null)))
			.isInstanceOfSatisfying(ApiException.class, ex -> {
				assertThat(ex.getStatus()).isEqualTo(HttpStatus.TOO_MANY_REQUESTS);
				assertThat(ex.getCode()).isEqualTo("REWARD_FREQUENCY_LIMIT_EXCEEDED");
				assertThat(ex.getMessage()).contains("1").contains("30");
			});
		verify(repository, never()).createVoucher(any(), any(), any());
	}

	@Test
	void tc03_customQuotaAllowsSecondClaimAndBlocksThird() {
		stubBusinessAndReward(2, 7);
		when(repository.findCustomerByPhone(BIZ_ID, "0987654321"))
			.thenReturn(Optional.of(new CustomerRow(CUSTOMER_ID, BIZ_ID, "0987654321")));
		when(repository.findActiveVoucher(CUSTOMER_ID, REWARD_ID)).thenReturn(Optional.empty());
		when(repository.countVouchersByPhoneInWindow(eq(BIZ_ID), eq("0987654321"), any())).thenReturn(1L);
		when(repository.createVoucher(eq(CUSTOMER_ID), eq(REWARD_ID), any()))
			.thenReturn(new VoucherRow(VOUCHER_ID, "CX-NEW002", REWARD_ID, CUSTOMER_ID, "ACTIVE"));
		when(repository.findExistingMessage(eq(CUSTOMER_ID), eq("SMS"), any())).thenReturn(Optional.empty());
		when(sender.send(eq("SMS"), eq("0987654321"), any(), eq("CX-NEW002")))
			.thenReturn(new SendOutcome("SENT", true, "sim-2", null));
		when(repository.createOutboundMessage(any(), any(), any(), any(), any(), any(), any(), any()))
			.thenReturn(new OutboundMessageRow(UUID.randomUUID(), CUSTOMER_ID, "SMS", "msg", "SENT",
					OffsetDateTime.now(), OffsetDateTime.now(), "sim-2"));

		var ok = service.claimReward(new ClaimRewardRequest(BIZ_ID, "0987654321", "SMS", null, null));
		assertThat(ok.voucherCode()).isEqualTo("CX-NEW002");

		when(repository.countVouchersByPhoneInWindow(eq(BIZ_ID), eq("0987654321"), any())).thenReturn(2L);
		assertThatThrownBy(() -> service.claimReward(new ClaimRewardRequest(BIZ_ID, "0987654321", "SMS", null, null)))
			.isInstanceOfSatisfying(ApiException.class, ex -> {
				assertThat(ex.getStatus()).isEqualTo(HttpStatus.TOO_MANY_REQUESTS);
				assertThat(ex.getCode()).isEqualTo("REWARD_FREQUENCY_LIMIT_EXCEEDED");
				assertThat(ex.getMessage()).contains("2").contains("7");
			});
	}

	@Test
	void tc04_activeVoucherReturnsIdempotentlyWithoutHittingLimit() {
		stubBusinessAndReward(1, 30);
		when(repository.findCustomerByPhone(BIZ_ID, "0987654321"))
			.thenReturn(Optional.of(new CustomerRow(CUSTOMER_ID, BIZ_ID, "0987654321")));
		when(repository.findActiveVoucher(CUSTOMER_ID, REWARD_ID))
			.thenReturn(Optional.of(new VoucherRow(VOUCHER_ID, "CX-ACTIVE", REWARD_ID, CUSTOMER_ID, "ACTIVE")));
		when(repository.findExistingMessage(eq(CUSTOMER_ID), eq("ZALO"), any()))
			.thenReturn(Optional.of(new OutboundMessageRow(UUID.randomUUID(), CUSTOMER_ID, "ZALO", "msg", "PENDING",
					OffsetDateTime.now(), null, null)));

		var res = service.claimReward(new ClaimRewardRequest(BIZ_ID, "0987654321", "ZALO", null, null));

		assertThat(res.voucherCode()).isEqualTo("CX-ACTIVE");
		verify(repository, never()).countVouchersByPhoneInWindow(any(), any(), any());
		verify(repository, never()).createVoucher(any(), any(), any());
	}

	@Test
	void tc05_unconfiguredRewardReturns400() {
		when(repository.findBusiness(BIZ_ID)).thenReturn(Optional.of(new BusinessDelayRow(BIZ_ID, "QA Cafe", 0)));
		when(repository.findDefaultReward(BIZ_ID)).thenReturn(Optional.empty());

		assertThatThrownBy(() -> service.claimReward(new ClaimRewardRequest(BIZ_ID, "0987654321", "ZALO", null, null)))
			.isInstanceOfSatisfying(ApiException.class, ex -> {
				assertThat(ex.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
				assertThat(ex.getCode()).isEqualTo("REWARD_NOT_CONFIGURED");
			});
	}

}
