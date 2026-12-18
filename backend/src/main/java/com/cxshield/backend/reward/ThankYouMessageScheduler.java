package com.cxshield.backend.reward;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.cxshield.backend.reward.ThankYouRewardRepository.DueMessageRow;
import com.cxshield.backend.reward.ThankYouSender.SendOutcome;

/**
 * Tiến trình định kỳ kiểm tra outbound_messages đến hạn (PENDING và scheduled_at <= now()) để gửi tin cảm ơn.
 */
@Component
public class ThankYouMessageScheduler {

	private static final Logger log = LoggerFactory.getLogger(ThankYouMessageScheduler.class);
	static final int BATCH_SIZE = 50;

	private final ThankYouRewardRepository repository;
	private final ThankYouSender sender;
	private final Set<UUID> inFlightIds = ConcurrentHashMap.newKeySet();

	public ThankYouMessageScheduler(ThankYouRewardRepository repository, ThankYouSender sender) {
		this.repository = repository;
		this.sender = sender;
	}

	@Scheduled(fixedDelay = 60_000)
	public void processDueMessages() {
		List<DueMessageRow> dueMessages = repository.findDuePendingMessages(OffsetDateTime.now(), BATCH_SIZE);
		for (DueMessageRow message : dueMessages) {
			if (message.id() == null || !inFlightIds.add(message.id())) {
				continue;
			}
			try {
				processSingle(message);
			}
			finally {
				inFlightIds.remove(message.id());
			}
		}
	}

	/** Tin Zalo lỗi và được bật dự phòng thì chuyển sang SMS (SCRUM-285). */
	private void fallbackToSms(DueMessageRow message) {
		if (!"ZALO".equals(message.channel())) {
			return;
		}
		try {
			repository.createSmsFallback(message.id());
		}
		catch (RuntimeException ex) {
			log.warn("Không tạo được tin SMS dự phòng cho {}: {}", message.id(), ex.getClass().getSimpleName());
		}
	}

	private void processSingle(DueMessageRow message) {
		if (!"PENDING".equals(message.status())) {
			return;
		}
		String phone = message.customers() != null ? message.customers().phone() : null;
		if (phone == null || phone.isBlank()) {
			repository.updateOutboundMessageStatus(message.id(), "FAILED", null, null,
					"Thiếu số điện thoại khách hàng.");
			return;
		}
		try {
			SendOutcome outcome = sender.send(message.channel(), phone, message.content(), null);
			if (outcome.simulated()) {
				// SCRUM-619: tin hẹn giờ đã đến hạn nhưng vẫn chưa có credentials thật -> đánh dấu FAILED
				// để tránh kẹt PENDING và scheduler lặp lại vô hạn mỗi phút.
				String reason = outcome.errorMessage() != null && !outcome.errorMessage().isBlank()
						? outcome.errorMessage()
						: "Chưa cấu hình nhà cung cấp gửi tin " + message.channel() + ".";
				repository.updateOutboundMessageStatus(message.id(), "FAILED", null, null, reason);
				fallbackToSms(message);
				return;
			}
			OffsetDateTime sentAt = "SENT".equals(outcome.status()) ? OffsetDateTime.now() : null;
			repository.updateOutboundMessageStatus(message.id(), outcome.status(), sentAt, outcome.providerMsgId(),
					outcome.errorMessage());
			if ("FAILED".equals(outcome.status())) {
				fallbackToSms(message);
			}
		}
		catch (Exception ex) {
			log.error("Lỗi gửi tin nhắn trễ id={}: {}", message.id(), ex.getMessage(), ex);
			repository.updateOutboundMessageStatus(message.id(), "FAILED", null, null, ex.getMessage());
		}
	}

}
