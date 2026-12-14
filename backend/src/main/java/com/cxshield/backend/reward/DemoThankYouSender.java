package com.cxshield.backend.reward;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Bộ gửi tin Zalo ZNS / SMS: kiểm tra credentials thực tế; nếu thiếu credentials sẽ chạy ở chế độ mô phỏng
 * (trả về PENDING + simulated=true, tuyệt đối không báo đã gửi thành công).
 */
@Component
public class DemoThankYouSender implements ThankYouSender {

	private static final Logger log = LoggerFactory.getLogger(DemoThankYouSender.class);

	private final String zaloZnsToken;
	private final String smsApiKey;

	public DemoThankYouSender(@Value("${cxshield.messaging.zalo-zns-token:}") String zaloZnsToken,
			@Value("${cxshield.messaging.sms-api-key:}") String smsApiKey) {
		this.zaloZnsToken = zaloZnsToken == null ? "" : zaloZnsToken.trim();
		this.smsApiKey = smsApiKey == null ? "" : smsApiKey.trim();
	}

	@Override
	public SendOutcome send(String channel, String phone, String content, String voucherCode) {
		if ("ZALO".equals(channel) && zaloZnsToken.isEmpty()) {
			log.info("Zalo ZNS credentials chưa được cấu hình; giữ tin nhắn ở trạng thái PENDING (mô phỏng).");
			return SendOutcome.simulatedPending("Chưa cấu hình Zalo ZNS credentials (chế độ mô phỏng).");
		}
		if ("SMS".equals(channel) && smsApiKey.isEmpty()) {
			log.info("SMS credentials chưa được cấu hình; giữ tin nhắn ở trạng thái PENDING (mô phỏng).");
			return SendOutcome.simulatedPending("Chưa cấu hình SMS credentials (chế độ mô phỏng).");
		}
		// Khi có credentials thật, tích hợp HTTP client tới nhà cung cấp tại đây.
		return SendOutcome.simulatedPending("Chưa kết nối nhà cung cấp " + channel + " thực tế (chế độ mô phỏng).");
	}

}
