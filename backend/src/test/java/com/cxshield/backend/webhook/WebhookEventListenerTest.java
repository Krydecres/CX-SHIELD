package com.cxshield.backend.webhook;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.cxshield.backend.event.FeedbackCreatedEvent;
import com.cxshield.backend.event.ReviewSubmittedEvent;
import com.cxshield.backend.event.VoucherUsedEvent;

class WebhookEventListenerTest {

	@Test
	void dispatchesNewReviewOneStarAlertAndVoucherUsed() {
		WebhookDispatcher dispatcher = mock(WebhookDispatcher.class);
		WebhookEventListener listener = new WebhookEventListener(dispatcher);

		UUID branchId = UUID.randomUUID();
		UUID businessId = UUID.randomUUID();

		listener.onReviewSubmitted(new ReviewSubmittedEvent(UUID.randomUUID(), branchId, businessId, 5, Instant.now()));
		verify(dispatcher).dispatchAsync(eq(branchId), eq("new_review"), any(), any());

		listener.onFeedbackCreated(
				new FeedbackCreatedEvent(UUID.randomUUID(), UUID.randomUUID(), branchId, 2, false, false));
		verify(dispatcher, never()).dispatchAsync(eq(branchId), eq("one_star_alert"), any(), any());

		listener.onFeedbackCreated(
				new FeedbackCreatedEvent(UUID.randomUUID(), UUID.randomUUID(), branchId, 1, true, true));
		verify(dispatcher).dispatchAsync(eq(branchId), eq("one_star_alert"), any(), any());

		listener.onVoucherUsed(
				new VoucherUsedEvent(UUID.randomUUID(), "CX-999", businessId, branchId, UUID.randomUUID(), Instant.now()));
		verify(dispatcher).dispatchAsync(eq(branchId), eq("voucher_used"), any(), any());
	}

}
