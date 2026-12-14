package com.cxshield.backend.push;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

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
			@Value("${app.push.fcm.service-account:}") String serviceAccount,
			@Value("${app.push.fcm.service-account-file:}") String serviceAccountFile, JsonMapper jsonMapper) {
		String account = isBlank(serviceAccount) ? readFile(serviceAccountFile) : serviceAccount;
		if (isBlank(projectId) || isBlank(account)) {
			log.info("Chưa cấu hình FCM — thông báo đẩy sẽ chỉ lưu vào hộp thư.");
			return new NoopPushSender();
		}
		try {
			RestClient client = RestClient.create();
			FcmPushSender sender = new FcmPushSender(projectId.trim(),
					new ServiceAccountTokenProvider(account, client, jsonMapper), client, jsonMapper);
			log.info("Đã bật đẩy thông báo qua FCM cho project {}.", projectId.trim());
			return sender;
		}
		catch (RuntimeException ex) {
			log.warn("Cấu hình FCM không hợp lệ ({}). Chuyển sang chỉ lưu hộp thư.", ex.getMessage());
			return new NoopPushSender();
		}
	}

	/**
	 * Đọc service account từ file đã tải ở Firebase Console.
	 *
	 * <p>
	 * Dễ hơn dán JSON một dòng vào {@code .env}: tải file về, đặt cạnh backend, khai
	 * báo đường dẫn. File này là bí mật, đã nằm trong {@code .gitignore}.
	 */
	private static String readFile(String path) {
		if (isBlank(path)) {
			return null;
		}
		Path file = Path.of(path.trim());
		if (!Files.isReadable(file)) {
			log.warn("Không đọc được service account tại {} — kiểm tra lại đường dẫn.", file.toAbsolutePath());
			return null;
		}
		try {
			return Files.readString(file, StandardCharsets.UTF_8);
		}
		catch (IOException ex) {
			log.warn("Lỗi đọc service account {}: {}", file, ex.getMessage());
			return null;
		}
	}

	private static boolean isBlank(String value) {
		return value == null || value.isBlank();
	}
}
