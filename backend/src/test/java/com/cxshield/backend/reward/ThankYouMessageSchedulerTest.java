package com.cxshield.backend.reward;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.cxshield.backend.reward.ThankYouRewardRepository.CustomerPhoneRef;
import com.cxshield.backend.reward.ThankYouRewardRepository.DueMessageRow;
import com.cxshield.backend.reward.ThankYouSender.SendOutcome;

class ThankYouMessageSchedulerTest {

	private static final UUID MSG_ID = UUID.fromString("11111111-1111-1111-1111-111111111111");
	private static final UUID CUSTOMER_ID = UUID.fromString("22222222-2222-2222-2222-222222222222");

	private ThankYouRewardRepository repository;
	private ThankYouSender sender;
	private ThankYouMessageScheduler scheduler;

	@BeforeEach
	void setUp() {
		repository = mock(ThankYouRewardRepository.class);
		sender = mock(ThankYouSender.class);
		scheduler = new ThankYouMessageScheduler(repository, sender);
	}

	@Test
	void sendsDuePendingMessageAndMarksSent() {
		when(repository.findDuePendingMessages(any(), anyInt())).thenReturn(List.of(
				new DueMessageRow(MSG_ID, CUSTOMER_ID, "ZALO", "Cảm ơn!", "PENDING", OffsetDateTime.now().minusMinutes(1),
						new CustomerPhoneRef("0901234567"))));
		when(sender.send("ZALO", "0901234567", "Cảm ơn!", null)).thenReturn(SendOutcome.sent("zalo-1"));

		scheduler.processDueMessages();

		verify(repository).updateOutboundMessageStatus(eq(MSG_ID), eq("SENT"), any(), eq("zalo-1"), isNull());
	}

	@Test
	void marksFailedWhenSimulatedOnDueScheduleToAvoidInfiniteRetry() {
		when(repository.findDuePendingMessages(any(), anyInt())).thenReturn(List.of(
				new DueMessageRow(MSG_ID, CUSTOMER_ID, "SMS", "Cảm ơn!", "PENDING", OffsetDateTime.now().minusMinutes(1),
						new CustomerPhoneRef("0901234567"))));
		when(sender.send("SMS", "0901234567", "Cảm ơn!", null))
			.thenReturn(SendOutcome.simulatedPending("Chưa cấu hình SMS credentials."));

		scheduler.processDueMessages();

		verify(repository).updateOutboundMessageStatus(eq(MSG_ID), eq("FAILED"), isNull(), isNull(),
				eq("Chưa cấu hình SMS credentials."));
	}

	@Test
	void marksFailedWhenSenderThrowsException() {
		when(repository.findDuePendingMessages(any(), anyInt())).thenReturn(List.of(
				new DueMessageRow(MSG_ID, CUSTOMER_ID, "ZALO", "Cảm ơn!", "PENDING", OffsetDateTime.now().minusMinutes(1),
						new CustomerPhoneRef("0901234567"))));
		when(sender.send("ZALO", "0901234567", "Cảm ơn!", null)).thenThrow(new RuntimeException("Provider timeout"));

		scheduler.processDueMessages();

		verify(repository).updateOutboundMessageStatus(eq(MSG_ID), eq("FAILED"), isNull(), isNull(),
				eq("Provider timeout"));
	}

	@Test
	void skipsNonPendingMessagesToPreventDuplicateSend() {
		when(repository.findDuePendingMessages(any(), anyInt())).thenReturn(List.of(
				new DueMessageRow(MSG_ID, CUSTOMER_ID, "ZALO", "Cảm ơn!", "SENT", OffsetDateTime.now().minusMinutes(1),
						new CustomerPhoneRef("0901234567"))));

		scheduler.processDueMessages();

		verify(sender, never()).send(any(), any(), any(), any());
		verify(repository, never()).updateOutboundMessageStatus(any(), any(), any(), any(), any());
	}

	@Test
	void failedZaloMessageRequestsSmsFallback() {
		when(repository.findDuePendingMessages(any(), anyInt())).thenReturn(List.of(
				new DueMessageRow(MSG_ID, CUSTOMER_ID, "ZALO", "Mời đánh giá", "PENDING",
						OffsetDateTime.now().minusMinutes(1), new CustomerPhoneRef("0901234567"))));
		when(sender.send("ZALO", "0901234567", "Mời đánh giá", null))
			.thenReturn(SendOutcome.failed("Zalo ZNS lỗi -124"));

		scheduler.processDueMessages();

		verify(repository).createSmsFallback(MSG_ID);
	}

	@Test
	void failedSmsMessageHasNoFurtherFallback() {
		when(repository.findDuePendingMessages(any(), anyInt())).thenReturn(List.of(
				new DueMessageRow(MSG_ID, CUSTOMER_ID, "SMS", "Mời đánh giá", "PENDING",
						OffsetDateTime.now().minusMinutes(1), new CustomerPhoneRef("0901234567"))));
		when(sender.send("SMS", "0901234567", "Mời đánh giá", null)).thenReturn(SendOutcome.failed("Hết tiền"));

		scheduler.processDueMessages();

		verify(repository, org.mockito.Mockito.never()).createSmsFallback(any());
	}

}
