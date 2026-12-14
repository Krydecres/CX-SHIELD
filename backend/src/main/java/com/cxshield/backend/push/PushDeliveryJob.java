package com.cxshield.backend.push;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * E35.2 / X6-01 — nhịp nền: đồng bộ cảnh báo mới rồi đẩy những thông báo còn chờ.
 *
 * <p>
 * Chưa cấu hình FCM thì {@code dispatchPending} trả về ngay, thông báo nằm lại hộp
 * thư. Mọi lỗi đều bị nuốt để một sự cố mạng không làm chết nhịp nền.
 */
@Component
public class PushDeliveryJob {

	private static final Logger log = LoggerFactory.getLogger(PushDeliveryJob.class);

	private static final int MIRROR_LIMIT = 200;

	private static final int DISPATCH_LIMIT = 50;

	private final PushNotificationService service;

	public PushDeliveryJob(PushNotificationService service) {
		this.service = service;
	}

	@Scheduled(fixedDelay = 60_000, initialDelay = 30_000)
	public void run() {
		try {
			int mirrored = service.mirrorAlerts(MIRROR_LIMIT);
			PushNotificationService.DispatchResult result = service.dispatchPending(DISPATCH_LIMIT);
			if (mirrored > 0 || result.delivered() > 0 || result.failed() > 0) {
				log.info("Đẩy thông báo: đồng bộ {} dòng, quét {} dòng, gửi {} thiết bị, lỗi {}.", mirrored,
						result.scanned(), result.delivered(), result.failed());
			}
		}
		catch (RuntimeException ex) {
			log.warn("Nhịp đẩy thông báo bỏ qua vòng này: {}", ex.getMessage());
		}
	}
}
