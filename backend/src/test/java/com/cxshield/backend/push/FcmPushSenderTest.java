package com.cxshield.backend.push;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.Signature;
import java.time.Instant;
import java.util.Base64;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;

import tools.jackson.databind.json.JsonMapper;

/** Kiểm tra nội dung gửi FCM và chữ ký JWT của service account — không cần mạng. */
class FcmPushSenderTest {

	private KeyPair keyPair;

	private ServiceAccountTokenProvider tokens;

	private FcmPushSender sender;

	private JsonMapper mapper;

	@BeforeEach
	void setUp() throws Exception {
		KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
		generator.initialize(2048);
		keyPair = generator.generateKeyPair();
		mapper = JsonMapper.builder().build();
		String pem = "-----BEGIN PRIVATE KEY-----\n"
				+ Base64.getMimeEncoder(64, "\n".getBytes(StandardCharsets.US_ASCII))
					.encodeToString(keyPair.getPrivate().getEncoded())
				+ "\n-----END PRIVATE KEY-----\n";
		String serviceAccount = mapper.writeValueAsString(Map.of("client_email", "push@cx-shield.iam.gserviceaccount.com",
				"private_key", pem, "token_uri", "https://oauth2.googleapis.com/token"));
		tokens = new ServiceAccountTokenProvider(serviceAccount, RestClient.create(), mapper);
		sender = new FcmPushSender("cx-shield", tokens, RestClient.create(), mapper);
	}

	@Test
	void serviceAccountDocDuocVaBaoDaCauHinh() {
		assertThat(tokens.isConfigured()).isTrue();
		assertThat(sender.isConfigured()).isTrue();
	}

	@Test
	void serviceAccountThieuKhoaThiBaoLoiRoRang() {
		assertThatThrownBy(() -> new ServiceAccountTokenProvider("{\"client_email\":\"a@b.c\"}", RestClient.create(),
				mapper)).isInstanceOf(PushSendException.class).hasMessageContaining("private_key");
	}

	@Test
	void jwtCoDuClaimVaChuKyHopLe() throws Exception {
		Instant now = Instant.parse("2026-12-09T02:00:00Z");

		String assertion = tokens.buildAssertion(now);
		String[] parts = assertion.split("\\.");
		assertThat(parts).hasSize(3);

		@SuppressWarnings("unchecked")
		Map<String, Object> header = mapper.readValue(decode(parts[0]), Map.class);
		@SuppressWarnings("unchecked")
		Map<String, Object> claims = mapper.readValue(decode(parts[1]), Map.class);
		assertThat(header.get("alg")).isEqualTo("RS256");
		assertThat(claims.get("iss")).isEqualTo("push@cx-shield.iam.gserviceaccount.com");
		assertThat(claims.get("scope")).isEqualTo(ServiceAccountTokenProvider.SCOPE);
		assertThat(claims.get("aud")).isEqualTo("https://oauth2.googleapis.com/token");
		assertThat(((Number) claims.get("iat")).longValue()).isEqualTo(now.getEpochSecond());
		assertThat(((Number) claims.get("exp")).longValue()).isEqualTo(now.getEpochSecond() + 3600);

		Signature verifier = Signature.getInstance("SHA256withRSA");
		verifier.initVerify(keyPair.getPublic());
		verifier.update((parts[0] + "." + parts[1]).getBytes(StandardCharsets.US_ASCII));
		assertThat(verifier.verify(Base64.getUrlDecoder().decode(parts[2]))).isTrue();
	}

	@Test
	void caKhanDiKenhUuTienCaoVaCoAmThanh() {
		String payload = sender.payload("device-token", message(true));

		assertThat(payload).contains("\"channel_id\":\"cx_urgent\"");
		assertThat(payload).contains("\"priority\":\"high\"");
		assertThat(payload).contains("\"apns-priority\":\"10\"");
		assertThat(payload).contains("\"deepLink\":\"/complaints/abc\"");
		assertThat(payload).contains("\"priority\":\"URGENT\"");
	}

	@Test
	void caBinhThuongDiKenhMacDinhVaKhongCoAmThanh() {
		String payload = sender.payload("device-token", message(false));

		assertThat(payload).contains("\"channel_id\":\"cx_default\"");
		assertThat(payload).contains("\"priority\":\"normal\"");
		assertThat(payload).contains("\"apns-priority\":\"5\"");
		assertThat(payload).doesNotContain("cx_urgent");
	}

	@Test
	void thietBiChuaCoTokenThiBaoLoiTruocKhiGoiMang() {
		assertThatThrownBy(() -> sender.send(" ", message(true))).isInstanceOf(PushSendException.class)
			.hasMessageContaining("token");
	}

	private static PushSender.PushMessage message(boolean urgent) {
		return new PushSender.PushMessage("Có góp ý mới", "Khách chấm 2 sao", "/complaints/abc", urgent,
				Map.of("notificationId", "n1", "category", "COMPLAINT"));
	}

	private static String decode(String part) {
		return new String(Base64.getUrlDecoder().decode(part), StandardCharsets.UTF_8);
	}
}
