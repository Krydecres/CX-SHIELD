package com.cxshield.backend.reward;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * Bộ gửi tin Zalo ZNS / SMS qua HTTP API cấu hình bằng biến môi trường.
 * Khi thiếu credentials sẽ trả về {@code simulatedPending}; khi đủ credentials sẽ gọi nhà cung cấp thật
 * và trả {@code SENT} hoặc {@code FAILED}.
 */
@Component
public class DemoThankYouSender implements ThankYouSender {

	private static final Logger log = LoggerFactory.getLogger(DemoThankYouSender.class);
	private static final ObjectMapper JSON = new ObjectMapper();

	private final String zaloZnsToken;
	private final String zaloZnsApiUrl;
	private final String zaloZnsTemplateId;
	private final String smsApiKey;
	private final String smsApiUrl;
	private final String smsFrom;
	private final RestClient client;

	public DemoThankYouSender(String zaloZnsToken, String smsApiKey) {
		this(zaloZnsToken, "https://business.openapi.zalo.me/message/template", "",
				smsApiKey, "", "ReviewFunnel", RestClient.builder());
	}

	@Autowired
	public DemoThankYouSender(
			@Value("${cxshield.messaging.zalo-zns-token:}") String zaloZnsToken,
			@Value("${cxshield.messaging.zalo-zns-api-url:https://business.openapi.zalo.me/message/template}") String zaloZnsApiUrl,
			@Value("${cxshield.messaging.zalo-zns-template-id:}") String zaloZnsTemplateId,
			@Value("${cxshield.messaging.sms-api-key:}") String smsApiKey,
			@Value("${cxshield.messaging.sms-api-url:}") String smsApiUrl,
			@Value("${cxshield.messaging.sms-from:ReviewFunnel}") String smsFrom) {
		this(zaloZnsToken, zaloZnsApiUrl, zaloZnsTemplateId, smsApiKey, smsApiUrl, smsFrom, RestClient.builder());
	}

	DemoThankYouSender(String zaloZnsToken, String zaloZnsApiUrl, String zaloZnsTemplateId,
			String smsApiKey, String smsApiUrl, String smsFrom, RestClient.Builder builder) {
		this.zaloZnsToken = trim(zaloZnsToken);
		this.zaloZnsApiUrl = trim(zaloZnsApiUrl);
		this.zaloZnsTemplateId = trim(zaloZnsTemplateId);
		this.smsApiKey = trim(smsApiKey);
		this.smsApiUrl = trim(smsApiUrl);
		String normalizedFrom = trim(smsFrom);
		this.smsFrom = normalizedFrom.isEmpty() ? "ReviewFunnel" : normalizedFrom;
		this.client = builder.build();
	}

	@Override
	public SendOutcome send(String channel, String phone, String content, String voucherCode) {
		if ("ZALO".equals(channel)) {
			return sendZaloZns(phone, content, voucherCode);
		}
		if ("SMS".equals(channel)) {
			return sendSms(phone, content);
		}
		return SendOutcome.failed("Kênh gửi tin không được hỗ trợ: " + channel);
	}

	@Override
	public boolean isReady(String channel) {
		if ("ZALO".equals(channel)) {
			return !zaloZnsToken.isEmpty() && !zaloZnsTemplateId.isEmpty() && !zaloZnsApiUrl.isEmpty();
		}
		return "SMS".equals(channel) && !smsApiKey.isEmpty() && !smsApiUrl.isEmpty();
	}

	private SendOutcome sendZaloZns(String phone, String content, String voucherCode) {
		if (!isReady("ZALO")) {
			log.info("Zalo ZNS credentials chưa được cấu hình; chạy ở chế độ mô phỏng.");
			return SendOutcome.simulatedPending(
					"Chưa cấu hình Zalo ZNS credentials (ZALO_ZNS_TOKEN / ZALO_ZNS_TEMPLATE_ID).");
		}
		Map<String, Object> templateData = new LinkedHashMap<>();
		templateData.put("message", content);
		if (voucherCode != null && !voucherCode.isBlank()) {
			templateData.put("voucher_code", voucherCode);
		}
		Map<String, Object> body = new LinkedHashMap<>();
		body.put("phone", normalizeZaloPhone(phone));
		body.put("template_id", zaloZnsTemplateId);
		body.put("template_data", templateData);
		body.put("tracking_id", "cxs-" + UUID.randomUUID());
		try {
			String rawResponse = client.post()
					.uri(zaloZnsApiUrl)
					.header("access_token", zaloZnsToken)
					.contentType(MediaType.APPLICATION_JSON)
					.body(body)
					.retrieve()
					.body(String.class);
			if (rawResponse != null && !rawResponse.isBlank()) {
				JsonNode root = JSON.readTree(rawResponse);
				int error = root.path("error").asInt(0);
				if (error != 0) {
					String errMsg = root.path("message").asText("Zalo ZNS trả về mã lỗi " + error);
					return SendOutcome.failed("Zalo ZNS lỗi " + error + ": " + errMsg);
				}
				String msgId = root.path("data").path("msg_id").asText("");
				return SendOutcome.sent(msgId.isBlank() ? "zns-" + UUID.randomUUID() : msgId);
			}
			return SendOutcome.sent("zns-" + UUID.randomUUID());
		}
		catch (Exception ex) {
			log.warn("Không gửi được Zalo ZNS: {}", ex.getMessage());
			return SendOutcome.failed("Không gửi được Zalo ZNS: " + ex.getMessage());
		}
	}

	private SendOutcome sendSms(String phone, String content) {
		if (!isReady("SMS")) {
			log.info("SMS credentials chưa được cấu hình; chạy ở chế độ mô phỏng.");
			return SendOutcome.simulatedPending("Chưa cấu hình SMS credentials (SMS_API_KEY / SMS_API_URL).");
		}
		Map<String, Object> body = new LinkedHashMap<>();
		body.put("to", phone);
		body.put("from", smsFrom);
		body.put("content", content);
		try {
			String rawResponse = client.post()
					.uri(smsApiUrl)
					.header("Authorization", "Bearer " + smsApiKey)
					.contentType(MediaType.APPLICATION_JSON)
					.body(body)
					.retrieve()
					.body(String.class);
			String msgId = extractMessageId(rawResponse);
			return SendOutcome.sent(msgId != null ? msgId : "sms-" + UUID.randomUUID());
		}
		catch (Exception ex) {
			log.warn("Không gửi được SMS cảm ơn: {}", ex.getMessage());
			return SendOutcome.failed("Không gửi được SMS: " + ex.getMessage());
		}
	}

	private static String extractMessageId(String rawResponse) {
		if (rawResponse == null || rawResponse.isBlank()) {
			return null;
		}
		try {
			JsonNode root = JSON.readTree(rawResponse);
			String id = root.path("id").asText("");
			if (id.isBlank()) {
				id = root.path("messageId").asText("");
			}
			return id.isBlank() ? null : id;
		}
		catch (Exception ignored) {
			return null;
		}
	}

	static String normalizeZaloPhone(String phone) {
		String p = phone == null ? "" : phone.trim();
		if (p.startsWith("+")) {
			p = p.substring(1);
		}
		if (p.startsWith("0")) {
			return "84" + p.substring(1);
		}
		return p;
	}

	private static String trim(String value) {
		return value == null ? "" : value.trim();
	}

}
