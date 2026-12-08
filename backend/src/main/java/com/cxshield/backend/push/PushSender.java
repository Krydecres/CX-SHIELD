package com.cxshield.backend.push;

import java.util.Map;

/**
 * E35.2 / X6-01 — cổng gửi thông báo đẩy tới thiết bị.
 *
 * <p>
 * Tách khỏi phần nghiệp vụ để có thể chạy không cần FCM khi phát triển: khi chưa
 * cấu hình, {@link #isConfigured()} trả {@code false} và service **không** đánh dấu
 * đã đẩy — các dòng ở lại trạng thái chờ, sẵn sàng gửi khi có khoá.
 */
public interface PushSender {

	/** Đã có đủ cấu hình để gửi thật chưa. */
	boolean isConfigured();

	/** Tên nhà cung cấp, dùng cho log và chẩn đoán. */
	String name();

	void send(String deviceToken, PushMessage message) throws PushSendException;

	/**
	 * Nội dung một thông báo đẩy.
	 *
	 * @param urgent ca khẩn: đẩy ở mức ưu tiên cao, có âm thanh riêng trên Android
	 * @param data   dữ liệu kèm theo, luôn có {@code deepLink} để app mở đúng màn hình
	 */
	record PushMessage(String title, String body, String deepLink, boolean urgent, Map<String, String> data) {
	}
}
