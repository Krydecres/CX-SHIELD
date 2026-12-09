package com.cxshield.backend.push;

import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import tools.jackson.databind.json.JsonMapper;

/**
 * Gửi thông báo đẩy qua Firebase Cloud Messaging HTTP v1.
 *
 * <p>
 * Cần hai biến cấu hình: {@code app.push.fcm.project-id} và
 * {@code app.push.fcm.service-account} (nội dung JSON của service account, dán
 * nguyên văn). Thiếu một trong hai thì {@link #isConfigured()} trả {@code false}.
 */
public class FcmPushSender implements PushSender {

	private static final String ENDPOINT = "https://fcm.googleapis.com/v1/projects/%s/messages:send";

	private static final String URGENT_CHANNEL = "cx_urgent";

	private static final String DEFAULT_CHANNEL = "cx_default";

	private final String projectId;

	private final ServiceAccountTokenProvider tokens;

	private final RestClient restClient;

	private final JsonMapper mapper;

	public FcmPushSender(String projectId, ServiceAccountTokenProvider tokens, RestClient restClient,
			JsonMapper mapper) {
		this.projectId = projectId;
		this.tokens = tokens;
		this.restClient = restClient;
		this.mapper = mapper;
	}

	@Override
	public boolean isConfigured() {
		return projectId != null && !projectId.isBlank() && tokens != null && tokens.isConfigured();
	}

	@Override
	public String name() {
		return "fcm";
	}

	@Override
	public void send(String deviceToken, PushMessage message) {
		if (deviceToken == null || deviceToken.isBlank()) {
			throw new PushSendException("Thiết bị chưa có token đẩy.");
		}
		String body = payload(deviceToken, message);
		try {
			restClient.post()
				.uri(ENDPOINT.formatted(projectId))
				.header("Authorization", "Bearer " + tokens.accessToken())
				.contentType(MediaType.APPLICATION_JSON)
				.body(body)
				.retrieve()
				.toBodilessEntity();
		}
		catch (RestClientResponseException ex) {
			throw new PushSendException(
					"FCM trả " + ex.getStatusCode().value() + ": " + shorten(ex.getResponseBodyAsString()),
					ex.getStatusCode().value(), ex);
		}
		catch (RuntimeException ex) {
			throw new PushSendException("Không gọi được FCM: " + ex.getMessage(), ex);
		}
	}

	/** Thân request gửi FCM. Tách riêng để test không cần mạng. */
	String payload(String deviceToken, PushMessage message) {
		Map<String, Object> data = new LinkedHashMap<>();
		if (message.data() != null) {
			message.data().forEach((key, value) -> {
				if (value != null) {
					data.put(key, value);
				}
			});
		}
		if (message.deepLink() != null) {
			data.put("deepLink", message.deepLink());
		}
		data.put("priority", message.urgent() ? "URGENT" : "NORMAL");

		Map<String, Object> androidNotification = new LinkedHashMap<>();
		androidNotification.put("channel_id", message.urgent() ? URGENT_CHANNEL : DEFAULT_CHANNEL);
		if (message.urgent()) {
			androidNotification.put("sound", "default");
		}

		Map<String, Object> android = new LinkedHashMap<>();
		android.put("priority", message.urgent() ? "high" : "normal");
		android.put("notification", androidNotification);

		Map<String, Object> aps = new LinkedHashMap<>();
		if (message.urgent()) {
			aps.put("sound", "default");
			aps.put("interruption-level", "time-sensitive");
		}
		Map<String, Object> apnsPayload = new LinkedHashMap<>();
		apnsPayload.put("aps", aps);

		Map<String, Object> apns = new LinkedHashMap<>();
		apns.put("headers", Map.of("apns-priority", message.urgent() ? "10" : "5"));
		apns.put("payload", apnsPayload);

		Map<String, Object> notification = new LinkedHashMap<>();
		notification.put("title", message.title());
		notification.put("body", message.body());

		Map<String, Object> payload = new LinkedHashMap<>();
		payload.put("token", deviceToken);
		payload.put("notification", notification);
		payload.put("data", data);
		payload.put("android", android);
		payload.put("apns", apns);

		try {
			return mapper.writeValueAsString(Map.of("message", payload));
		}
		catch (RuntimeException ex) {
			throw new PushSendException("Không dựng được nội dung FCM.", ex);
		}
	}

	private static String shorten(String text) {
		if (text == null) {
			return "";
		}
		return text.length() <= 300 ? text : text.substring(0, 300) + "…";
	}
}
