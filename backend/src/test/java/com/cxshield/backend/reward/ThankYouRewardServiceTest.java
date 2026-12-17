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
import com.cxshield.backend.db.Db;
import com.cxshield.backend.reward.ThankYouRewardRepository.BusinessDelayRow;
import com.cxshield.backend.reward.ThankYouRewardRepository.CustomerRow;
import com.cxshield.backend.reward.ThankYouRewardRepository.OutboundMessageRow;
import com.cxshield.backend.reward.ThankYouRewardRepository.RewardRow;
import com.cxshield.backend.reward.ThankYouRewardRepository.VoucherRow;
import com.cxshield.backend.reward.ThankYouSender.SendOutcome;
import com.cxshield.backend.reward.dto.RewardDtos.ClaimRewardRequest;
import com.cxshield.backend.reward.dto.RewardDtos.ClaimRewardResponse;

class ThankYouRewardServiceTest {

	private static final UUID BUSINESS_ID = UUID.fromString("11111111-1111-1111-1111-111111111111");
	private static final UUID REWARD_ID = UUID.fromString("22222222-2222-2222-2222-222222222222");
	private static final UUID CUSTOMER_ID = UUID.fromString("33333333-3333-3333-3333-333333333333");
	private static final UUID VOUCHER_ID = UUID.fromString("44444444-4444-4444-4444-444444444444");
	private static final UUID MESSAGE_ID = UUID.fromString("55555555-5555-5555-5555-555555555555");

	private ThankYouRewardRepository repository;
	private ThankYouSender sender;
	private Db db;
	private ThankYouRewardService service;

	@BeforeEach
	void setUp() {
		repository = mock(ThankYouRewardRepository.class);
		sender = mock(ThankYouSender.class);
		db = mock(Db.class);
		when(db.service()).thenReturn(Db.Session.SERVICE);
		service = new ThankYouRewardService(repository, sender, db);
	}

	@Test
	void markVoucherUsedScopesLookupToBusinessSoCrossBusinessCodeIsNotFound() {
		// Audit SCRUM-139: mã thuộc cơ sở khác không được tìm thấy qua đường scoped-theo-business.
		when(repository.findVoucherByCode(BUSINESS_ID, "CX-OTHER1")).thenReturn(Optional.empty());

		assertThatThrownBy(() -> service.markVoucherUsed(BUSINESS_ID,
				UUID.fromString("66666666-6666-6666-6666-666666666666"), "CX-OTHER1"))
			.isInstanceOfSatisfying(ApiException.class, ex -> {
				assertThat(ex.getCode()).isEqualTo("VOUCHER_NOT_FOUND");
				assertThat(ex.getStatus()).isEqualTo(HttpStatus.NOT_FOUND);
			});
		verify(repository, never()).markVoucherUsed(any());
	}

	@Test
	void markVoucherUsedMarksActiveVoucherOfSameBusiness() {
		UUID branchId = UUID.fromString("66666666-6666-6666-6666-666666666666");
		when(repository.findVoucherByCode(BUSINESS_ID, "CX-ABC123"))
			.thenReturn(Optional.of(new VoucherRow(VOUCHER_ID, "CX-ABC123", REWARD_ID, CUSTOMER_ID, "ACTIVE")));
		when(repository.markVoucherUsed(VOUCHER_ID))
			.thenReturn(new VoucherRow(VOUCHER_ID, "CX-ABC123", REWARD_ID, CUSTOMER_ID, "USED"));

		VoucherRow result = service.markVoucherUsed(BUSINESS_ID, branchId, "CX-ABC123");

		assertThat(result.status()).isEqualTo("USED");
		verify(repository).findVoucherByCode(BUSINESS_ID, "CX-ABC123");
	}

	@Test
	void normalizesVietnamesePhoneNumbers() {
		assertThat(ThankYouRewardService.normalizePhone(" +84901234567 ")).isEqualTo("0901234567");
		assertThat(ThankYouRewardService.normalizePhone("0901234567")).isEqualTo("0901234567");
	}

	@Test
	void createsCustomerVoucherAndSendsImmediatelyWhenProviderConfirms() {
		stubBusinessAndReward(0);
		when(repository.findCustomerByPhone(BUSINESS_ID, "0901234567")).thenReturn(Optional.empty());
		when(repository.createCustomer(BUSINESS_ID, "0901234567"))
			.thenReturn(new CustomerRow(CUSTOMER_ID, BUSINESS_ID, "0901234567"));
		when(repository.findActiveVoucher(CUSTOMER_ID, REWARD_ID)).thenReturn(Optional.empty());
		when(repository.createVoucher(eq(CUSTOMER_ID), eq(REWARD_ID), any()))
			.thenReturn(new VoucherRow(VOUCHER_ID, "CX-ABC123", REWARD_ID, CUSTOMER_ID, "ACTIVE"));
		when(repository.findExistingMessage(eq(CUSTOMER_ID), eq("ZALO"), any())).thenReturn(Optional.empty());
		when(sender.send(eq("ZALO"), eq("0901234567"), any(), eq("CX-ABC123")))
			.thenReturn(SendOutcome.sent("zalo-msg-1"));
		when(repository.createOutboundMessage(eq(CUSTOMER_ID), eq("ZALO"), any(), eq("SENT"), any(), any(),
				eq("zalo-msg-1"), any()))
			.thenReturn(new OutboundMessageRow(MESSAGE_ID, CUSTOMER_ID, "ZALO", "msg", "SENT", OffsetDateTime.now(),
					OffsetDateTime.now(), "zalo-msg-1"));

		ClaimRewardResponse res = service
			.claimReward(new ClaimRewardRequest(BUSINESS_ID, "+84901234567", "ZALO", null, null));

		assertThat(res.voucherCode()).isEqualTo("CX-ABC123");
		assertThat(res.messageStatus()).isEqualTo("SENT");
		assertThat(res.simulated()).isFalse();
	}

	@Test
	void keepsPendingSimulatedWhenCredentialsMissing() {
		stubBusinessAndReward(0);
		when(repository.findCustomerByPhone(BUSINESS_ID, "0901234567"))
			.thenReturn(Optional.of(new CustomerRow(CUSTOMER_ID, BUSINESS_ID, "0901234567")));
		when(repository.findActiveVoucher(CUSTOMER_ID, REWARD_ID))
			.thenReturn(Optional.of(new VoucherRow(VOUCHER_ID, "CX-EXIST1", REWARD_ID, CUSTOMER_ID, "ACTIVE")));
		when(repository.findExistingMessage(eq(CUSTOMER_ID), eq("SMS"), any())).thenReturn(Optional.empty());

		ThankYouRewardService demoService = new ThankYouRewardService(repository, new DemoThankYouSender("", ""), db);
		when(repository.createOutboundMessage(eq(CUSTOMER_ID), eq("SMS"), any(), eq("PENDING"), any(), any(), any(),
				any()))
			.thenReturn(new OutboundMessageRow(MESSAGE_ID, CUSTOMER_ID, "SMS", "msg", "PENDING", OffsetDateTime.now(),
					null, null));

		ClaimRewardResponse res = demoService
			.claimReward(new ClaimRewardRequest(BUSINESS_ID, "0901234567", "SMS", null, null));

		assertThat(res.messageStatus()).isEqualTo("PENDING");
		assertThat(res.simulated()).isTrue();
		verify(repository).touchCustomerVisit(CUSTOMER_ID);
		verify(repository, never()).createVoucher(any(), any(), any());
	}

	@Test
	void schedulesDelayedMessageWithoutImmediateSend() {
		stubBusinessAndReward(15);
		when(repository.findCustomerByPhone(BUSINESS_ID, "0901234567"))
			.thenReturn(Optional.of(new CustomerRow(CUSTOMER_ID, BUSINESS_ID, "0901234567")));
		when(repository.findActiveVoucher(CUSTOMER_ID, REWARD_ID))
			.thenReturn(Optional.of(new VoucherRow(VOUCHER_ID, "CX-EXIST1", REWARD_ID, CUSTOMER_ID, "ACTIVE")));
		when(repository.findExistingMessage(eq(CUSTOMER_ID), eq("ZALO"), any())).thenReturn(Optional.empty());
		when(repository.createOutboundMessage(eq(CUSTOMER_ID), eq("ZALO"), any(), eq("PENDING"), any(), any(), any(),
				any()))
			.thenReturn(new OutboundMessageRow(MESSAGE_ID, CUSTOMER_ID, "ZALO", "msg", "PENDING",
					OffsetDateTime.now().plusMinutes(15), null, null));

		ClaimRewardResponse res = service
			.claimReward(new ClaimRewardRequest(BUSINESS_ID, "0901234567", "ZALO", null, null));

		assertThat(res.messageStatus()).isEqualTo("PENDING");
		assertThat(res.notice()).contains("15 phút");
		verify(sender, never()).send(any(), any(), any(), any());
	}

	@Test
	void preventsDuplicateOutboundMessageOnRepeatRequest() {
		stubBusinessAndReward(0);
		when(repository.findCustomerByPhone(BUSINESS_ID, "0901234567"))
			.thenReturn(Optional.of(new CustomerRow(CUSTOMER_ID, BUSINESS_ID, "0901234567")));
		when(repository.findActiveVoucher(CUSTOMER_ID, REWARD_ID))
			.thenReturn(Optional.of(new VoucherRow(VOUCHER_ID, "CX-EXIST1", REWARD_ID, CUSTOMER_ID, "ACTIVE")));
		when(repository.findExistingMessage(eq(CUSTOMER_ID), eq("ZALO"), any())).thenReturn(Optional.of(
				new OutboundMessageRow(MESSAGE_ID, CUSTOMER_ID, "ZALO", "msg", "SENT", OffsetDateTime.now(),
						OffsetDateTime.now(), "msg-1")));

		ClaimRewardResponse res = service
			.claimReward(new ClaimRewardRequest(BUSINESS_ID, "0901234567", "ZALO", null, null));

		assertThat(res.messageId()).isEqualTo(MESSAGE_ID);
		verify(repository, never()).createOutboundMessage(any(), any(), any(), any(), any(), any(), any(), any());
		verify(sender, never()).send(any(), any(), any(), any());
	}

	@Test
	void throwsNotFoundWhenBusinessMissing() {
		when(repository.findBusiness(BUSINESS_ID)).thenReturn(Optional.empty());

		assertThatThrownBy(() -> service.claimReward(new ClaimRewardRequest(BUSINESS_ID, "0901234567", "ZALO", null, null)))
			.isInstanceOf(ApiException.class)
			.satisfies(ex -> assertThat(((ApiException) ex).getStatus()).isEqualTo(HttpStatus.NOT_FOUND));
	}

	// SCRUM-167 (E19.2): SĐT đã nhận đủ số voucher tối đa trong cửa sổ tần suất (mặc định 1 lần/30 ngày)
	// thì claim mới bị chặn 429 REWARD_FREQUENCY_LIMIT_EXCEEDED và không cấp voucher mới.
	@Test
	void blocksClaimWhenPhoneReachedFrequencyLimit() {
		stubBusinessAndReward(0);
		when(repository.findCustomerByPhone(BUSINESS_ID, "0901234567"))
			.thenReturn(Optional.of(new CustomerRow(CUSTOMER_ID, BUSINESS_ID, "0901234567")));
		when(repository.findActiveVoucher(CUSTOMER_ID, REWARD_ID)).thenReturn(Optional.empty());
		when(repository.countVouchersByPhoneInWindow(eq(BUSINESS_ID), eq("0901234567"), any())).thenReturn(1L);

		assertThatThrownBy(() -> service.claimReward(new ClaimRewardRequest(BUSINESS_ID, "0901234567", "ZALO", null, null)))
			.isInstanceOf(ApiException.class)
			.satisfies(ex -> assertThat(((ApiException) ex).getStatus()).isEqualTo(HttpStatus.TOO_MANY_REQUESTS))
			.hasFieldOrPropertyWithValue("code", "REWARD_FREQUENCY_LIMIT_EXCEEDED");
		verify(repository, never()).createVoucher(any(), any(), any());
		verify(db).insert(eq(Db.Session.SERVICE), eq("fraud_block_logs"), any());
	}

	// SCRUM-167 (E19.2): khách đã có voucher ACTIVE thì nhận lại đúng mã đó, không tính là claim mới
	// nên không bị chặn tần suất dù số voucher trong cửa sổ đã vượt giới hạn.
	@Test
	void allowsClaimWhenActiveVoucherExistsEvenAtFrequencyLimit() {
		stubBusinessAndReward(0);
		when(repository.findCustomerByPhone(BUSINESS_ID, "0901234567"))
			.thenReturn(Optional.of(new CustomerRow(CUSTOMER_ID, BUSINESS_ID, "0901234567")));
		when(repository.findActiveVoucher(CUSTOMER_ID, REWARD_ID))
			.thenReturn(Optional.of(new VoucherRow(VOUCHER_ID, "CX-EXIST1", REWARD_ID, CUSTOMER_ID, "ACTIVE")));
		when(repository.findExistingMessage(eq(CUSTOMER_ID), eq("ZALO"), any())).thenReturn(Optional.of(
				new OutboundMessageRow(MESSAGE_ID, CUSTOMER_ID, "ZALO", "msg", "SENT", OffsetDateTime.now(),
						OffsetDateTime.now(), "msg-1")));
		when(repository.countVouchersByPhoneInWindow(any(), any(), any())).thenReturn(99L);

		ClaimRewardResponse res = service
			.claimReward(new ClaimRewardRequest(BUSINESS_ID, "0901234567", "ZALO", null, null));

		assertThat(res.voucherCode()).isEqualTo("CX-EXIST1");
		verify(repository, never()).createVoucher(any(), any(), any());
	}

	@Test
	void ignoresClientSuppliedDelayMinutesAndUsesBusinessConfig() {
		stubBusinessAndReward(0);
		when(repository.findCustomerByPhone(BUSINESS_ID, "0901234567")).thenReturn(Optional.empty());
		when(repository.createCustomer(BUSINESS_ID, "0901234567"))
			.thenReturn(new CustomerRow(CUSTOMER_ID, BUSINESS_ID, "0901234567"));
		when(repository.findActiveVoucher(CUSTOMER_ID, REWARD_ID)).thenReturn(Optional.empty());
		when(repository.createVoucher(eq(CUSTOMER_ID), eq(REWARD_ID), any()))
			.thenReturn(new VoucherRow(VOUCHER_ID, "CX-NOW01", REWARD_ID, CUSTOMER_ID, "ACTIVE"));
		when(repository.findExistingMessage(eq(CUSTOMER_ID), eq("ZALO"), any())).thenReturn(Optional.empty());
		when(sender.send(eq("ZALO"), eq("0901234567"), any(), eq("CX-NOW01")))
			.thenReturn(SendOutcome.sent("zalo-now-1"));
		when(repository.createOutboundMessage(eq(CUSTOMER_ID), eq("ZALO"), any(), eq("SENT"), any(), any(),
				eq("zalo-now-1"), any()))
			.thenReturn(new OutboundMessageRow(MESSAGE_ID, CUSTOMER_ID, "ZALO", "msg", "SENT", OffsetDateTime.now(),
					OffsetDateTime.now(), "zalo-now-1"));

		ClaimRewardResponse res = service
			.claimReward(new ClaimRewardRequest(BUSINESS_ID, "0901234567", "ZALO", null, 525600));

		assertThat(res.messageStatus()).isEqualTo("SENT");
		verify(sender).send(eq("ZALO"), eq("0901234567"), any(), eq("CX-NOW01"));
	}

	private void stubBusinessAndReward(int delayMinutes) {
		when(repository.findBusiness(BUSINESS_ID))
			.thenReturn(Optional.of(new BusinessDelayRow(BUSINESS_ID, "Phở Demo", delayMinutes)));
		when(repository.findDefaultReward(BUSINESS_ID))
			.thenReturn(Optional.of(new RewardRow(REWARD_ID, "Giảm 10%")));
	}

}
