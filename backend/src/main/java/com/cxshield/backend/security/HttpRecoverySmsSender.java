package com.cxshield.backend.security;

import java.util.LinkedHashMap;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import com.cxshield.backend.common.ApiException;

/**
 * Gửi SMS qua một HTTP endpoint cấu hình bằng biến môi trường.
 *
 * <p>
 * Body gửi đi: {@code {"to":"...","from":"...","content":"..."}} kèm
 * {@code Authorization: Bearer <SMS_API_KEY>}. Có thể trỏ tới Twilio proxy, eSMS, Viettel
 * hoặc bất kỳ gateway nội bộ nào chấp nhận định dạng này. Chưa cấu hình thì báo rõ để
 * frontend chuyển sang khôi phục bằng email thay vì giả vờ đã gửi.
 * </p>
 */
@Component
public class HttpRecoverySmsSender implements RecoverySmsSender {

	private static final Logger log = LoggerFactory.getLogger(HttpRecoverySmsSender.class);

	private final RestClient client;
	private final String apiKey;
	private final String apiUrl;
	private final String from;

	@Autowired
	public HttpRecoverySmsSender(@Value("${cxshield.messaging.sms-api-key:}") String apiKey,
			@Value("${cxshield.messaging.sms-api-url:}") String apiUrl,
			@Value("${cxshield.messaging.sms-from:ReviewFunnel}") String from) {
		this(apiKey, apiUrl, from, RestClient.builder());
	}

	HttpRecoverySmsSender(String apiKey, String apiUrl, String from, RestClient.Builder builder) {
		this.apiKey = apiKey == null ? "" : apiKey.trim();
		this.apiUrl = apiUrl == null ? "" : apiUrl.trim();
		this.from = from == null || from.isBlank() ? "ReviewFunnel" : from.trim();
		this.client = builder.build();
	}

	@Override
	public boolean isConfigured() {
		return !apiKey.isEmpty() && !apiUrl.isEmpty();
	}

	@Override
	public void send(String phone, String content) {
		if (!isConfigured()) {
			throw ApiException.badRequest("SMS_NOT_CONFIGURED",
					"Chưa cấu hình nhà cung cấp SMS. Vui lòng dùng khôi phục qua email.");
		}
		Map<String, Object> body = new LinkedHashMap<>();
		body.put("to", phone);
		body.put("from", from);
		body.put("content", content);
		try {
			client.post()
				.uri(apiUrl)
				.header("Authorization", "Bearer " + apiKey)
				.contentType(MediaType.APPLICATION_JSON)
				.body(body)
				.retrieve()
				.toBodilessEntity();
		}
		catch (Exception ex) {
			log.warn("Không gửi được SMS khôi phục tới {}: {}", maskPhone(phone), ex.getMessage());
			throw new ApiException(HttpStatus.BAD_GATEWAY, "SMS_SEND_FAILED",
					"Không gửi được SMS. Vui lòng thử lại hoặc dùng khôi phục qua email.");
		}
	}

	static String maskPhone(String phone) {
		if (phone == null || phone.length() < 4) {
			return "***";
		}
		return "***" + phone.substring(phone.length() - 3);
	}

}
