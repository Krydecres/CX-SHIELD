package com.cxshield.backend.urgent;

import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/**
 * Gửi SMS Flash và gọi điện thông báo (đọc nội dung bằng giọng nói) qua HTTP API của nhà cung cấp, cấu hình bằng
 * biến môi trường:
 * <ul>
 * <li>SMS Flash: {@code SMS_API_URL} / {@code SMS_API_KEY} (cùng gateway SMS của hệ thống), body
 * {@code {"to","from","content","flash":true}}.</li>
 * <li>Cuộc gọi: {@code VOICE_API_URL} / {@code VOICE_API_KEY}, body {@code {"to","message","language":"vi-VN"}}
 * (trỏ tới Stringee / Twilio / gateway nội bộ chấp nhận định dạng này).</li>
 * </ul>
 * Thiếu khoá thì báo lỗi rõ ràng, không giả vờ đã gửi.
 */
@Component
public class UrgentMessenger {

	/** Lỗi gửi kèm thông điệp tiếng Việt để lưu vào notifications. */
	public static class SendException extends RuntimeException {

		private static final long serialVersionUID = 1L;

		public SendException(String message) {
			super(message);
		}

	}

	private final RestClient client;
	private final String smsUrl;
	private final String smsKey;
	private final String smsFrom;
	private final String voiceUrl;
	private final String voiceKey;

	@Autowired
	public UrgentMessenger(@Value("${cxshield.messaging.sms-api-url:}") String smsUrl,
			@Value("${cxshield.messaging.sms-api-key:}") String smsKey,
			@Value("${cxshield.messaging.sms-from:ReviewFunnel}") String smsFrom,
			@Value("${cxshield.messaging.voice-api-url:}") String voiceUrl,
			@Value("${cxshield.messaging.voice-api-key:}") String voiceKey) {
		this(smsUrl, smsKey, smsFrom, voiceUrl, voiceKey, RestClient.builder());
	}

	UrgentMessenger(String smsUrl, String smsKey, String smsFrom, String voiceUrl, String voiceKey,
			RestClient.Builder builder) {
		this.smsUrl = trim(smsUrl);
		this.smsKey = trim(smsKey);
		this.smsFrom = trim(smsFrom).isEmpty() ? "ReviewFunnel" : trim(smsFrom);
		this.voiceUrl = trim(voiceUrl);
		this.voiceKey = trim(voiceKey);
		this.client = builder.build();
	}

	public boolean smsConfigured() {
		return !smsUrl.isEmpty() && !smsKey.isEmpty();
	}

	public boolean voiceConfigured() {
		return !voiceUrl.isEmpty() && !voiceKey.isEmpty();
	}

	public void sendFlashSms(String phone, String content) {
		if (!smsConfigured()) {
			throw new SendException("Chưa cấu hình nhà cung cấp SMS (SMS_API_URL / SMS_API_KEY).");
		}
		Map<String, Object> body = new LinkedHashMap<>();
		body.put("to", phone);
		body.put("from", smsFrom);
		body.put("content", content);
		body.put("flash", true);
		post(smsUrl, smsKey, body, "SMS Flash");
	}

	public void call(String phone, String message) {
		if (!voiceConfigured()) {
			throw new SendException("Chưa cấu hình nhà cung cấp cuộc gọi (VOICE_API_URL / VOICE_API_KEY).");
		}
		Map<String, Object> body = new LinkedHashMap<>();
		body.put("to", phone);
		body.put("message", message);
		body.put("language", "vi-VN");
		post(voiceUrl, voiceKey, body, "cuộc gọi");
	}

	private void post(String url, String key, Map<String, Object> body, String label) {
		try {
			client.post()
				.uri(url)
				.header("Authorization", "Bearer " + key)
				.contentType(MediaType.APPLICATION_JSON)
				.body(body)
				.retrieve()
				.toBodilessEntity();
		}
		catch (Exception ex) {
			throw new SendException("Không gửi được " + label + ": " + ex.getMessage());
		}
	}

	private static String trim(String value) {
		return value == null ? "" : value.trim();
	}

}
