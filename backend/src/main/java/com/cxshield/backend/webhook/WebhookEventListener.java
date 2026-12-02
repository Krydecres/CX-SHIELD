package com.cxshield.backend.webhook;

import java.util.Map;

import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import com.cxshield.backend.event.FeedbackCreatedEvent;
import com.cxshield.backend.event.ReviewSubmittedEvent;
import com.cxshield.backend.event.VoucherUsedEvent;

/**
 * Lắng nghe các sự kiện nghiệp vụ sau khi transaction đã commit và chuyển cho WebhookDispatcher gửi bất đồng bộ.
 */
@Component
public class WebhookEventListener {

	private final WebhookDispatcher dispatcher;

	public WebhookEventListener(WebhookDispatcher dispatcher) {
		this.dispatcher = dispatcher;
	}

	@EventListener
	public void onReviewSubmitted(ReviewSubmittedEvent event) {
		dispatcher.dispatchAsync(
				event.getBranchId(),
				WebhookEventType.NEW_REVIEW.code(),
				event.getResponseId().toString(),
				Map.of(
						"response_id", event.getResponseId().toString(),
						"star_rating", event.getStarRating()));
	}

	@EventListener
	public void onFeedbackCreated(FeedbackCreatedEvent event) {
		if (event.getStarRating() != 1) {
			return;
		}
		dispatcher.dispatchAsync(
				event.getBranchId(),
				WebhookEventType.ONE_STAR_ALERT.code(),
				event.getFeedbackId().toString(),
				Map.of(
						"feedback_id", event.getFeedbackId().toString(),
						"response_id", event.getResponseId().toString(),
						"star_rating", event.getStarRating(),
						"urgent_callback", event.isUrgentCallback()));
	}

	@EventListener
	public void onVoucherUsed(VoucherUsedEvent event) {
		dispatcher.dispatchAsync(
				event.getBranchId(),
				WebhookEventType.VOUCHER_USED.code(),
				event.getVoucherId().toString(),
				Map.of(
						"voucher_id", event.getVoucherId().toString(),
						"voucher_code", event.getVoucherCode(),
						"customer_id", event.getCustomerId().toString()));
	}

}
