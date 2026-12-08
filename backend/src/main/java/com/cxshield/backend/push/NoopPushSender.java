package com.cxshield.backend.push;

/**
 * Không gửi gì — dùng khi chưa cấu hình Firebase.
 *
 * <p>
 * {@link #isConfigured()} trả {@code false} nên service biết mà **không** đánh dấu
 * đã đẩy: thông báo nằm lại trong hộp thư và sẽ được đẩy khi có khoá.
 */
public class NoopPushSender implements PushSender {

	@Override
	public boolean isConfigured() {
		return false;
	}

	@Override
	public String name() {
		return "none";
	}

	@Override
	public void send(String deviceToken, PushMessage message) {
		throw new PushSendException("Chưa cấu hình FCM (app.push.fcm.project-id / service-account).");
	}
}
