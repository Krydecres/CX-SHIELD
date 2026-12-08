package com.cxshield.backend.push;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestClient;

import tools.jackson.databind.json.JsonMapper;

/**
 * Chọn nhà cung cấp đẩy thông báo: FCM khi đã cấu hình, ngược lại là bản rỗng.
 *
 * <p>
 * Cấu hình sai (JSON hỏng) cũng rơi về bản rỗng để ứng dụng vẫn khởi động được —
 * thông báo nằm lại trong hộp thư thay vì làm sập backend.
 */
@Configuration
public class PushSenderConfig {

	private static final Logger log = LoggerFactory.getLogger(PushSenderConfig.class);

	@Bean
	PushSender pushSender(@Value("${app.push.fcm.project-id:}") String projectId,
			@Value("${app.push.fcm.service-account:}") String serviceAccount, JsonMapper jsonMapper) {
		if (isBlank(projectId) || isBlank(serviceAccount)) {
			log.info("Chưa cấu hình FCM — thông báo đẩy sẽ chỉ lưu vào hộp thư.");
			return new NoopPushSender();
		}
		try {
			RestClient client = RestClient.create();
			FcmPushSender sender = new FcmPushSender(projectId.trim(),
					new ServiceAccountTokenProvider(serviceAccount, client, jsonMapper), client, jsonMapper);
			log.info("Đã bật đẩy thông báo qua FCM cho project {}.", projectId.trim());
			return sender;
		}
		catch (RuntimeException ex) {
			log.warn("Cấu hình FCM không hợp lệ ({}). Chuyển sang chỉ lưu hộp thư.", ex.getMessage());
			return new NoopPushSender();
		}
	}

	private static boolean isBlank(String value) {
		return value == null || value.isBlank();
	}
}
