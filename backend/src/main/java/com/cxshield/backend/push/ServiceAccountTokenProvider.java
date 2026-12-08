package com.cxshield.backend.push;

import java.nio.charset.StandardCharsets;
import java.security.KeyFactory;
import java.security.PrivateKey;
import java.security.Signature;
import java.security.spec.PKCS8EncodedKeySpec;
import java.time.Instant;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;

import tools.jackson.databind.json.JsonMapper;

/**
 * Đổi service account JSON của Firebase thành access token OAuth2 (RS256 JWT).
 *
 * <p>
 * Viết tay bằng {@code java.security} để không phải thêm thư viện Google Auth chỉ
 * cho một lời gọi. Token được nhớ tới gần lúc hết hạn.
 */
public class ServiceAccountTokenProvider {

	static final String SCOPE = "https://www.googleapis.com/auth/firebase.messaging";

	private static final String DEFAULT_TOKEN_URI = "https://oauth2.googleapis.com/token";

	private final JsonMapper mapper;

	private final RestClient restClient;

	private final String clientEmail;

	private final PrivateKey privateKey;

	private final String tokenUri;

	private String cachedToken;

	private Instant cachedUntil = Instant.EPOCH;

	public ServiceAccountTokenProvider(String serviceAccountJson, RestClient restClient, JsonMapper mapper) {
		this.restClient = restClient;
		this.mapper = mapper;
		try {
			@SuppressWarnings("unchecked")
			Map<String, Object> account = mapper.readValue(serviceAccountJson, Map.class);
			this.clientEmail = text(account.get("client_email"));
			String pem = text(account.get("private_key"));
			String uri = text(account.get("token_uri"));
			this.tokenUri = uri == null || uri.isBlank() ? DEFAULT_TOKEN_URI : uri;
			if (clientEmail == null || pem == null) {
				throw new PushSendException("Service account thiếu client_email hoặc private_key.");
			}
			this.privateKey = parsePrivateKey(pem);
		}
		catch (PushSendException ex) {
			throw ex;
		}
		catch (Exception ex) {
			throw new PushSendException("Không đọc được service account JSON của Firebase: " + ex.getMessage(), ex);
		}
	}

	public boolean isConfigured() {
		return clientEmail != null && !clientEmail.isBlank() && privateKey != null;
	}

	/** Access token còn hiệu lực, tự lấy mới khi sắp hết hạn. */
	public synchronized String accessToken() {
		Instant now = Instant.now();
		if (cachedToken != null && now.isBefore(cachedUntil)) {
			return cachedToken;
		}
		String form = "grant_type=urn:ietf:params:oauth:grant-type:jwt-bearer&assertion=" + buildAssertion(now);
		@SuppressWarnings("unchecked")
		Map<String, Object> response = restClient.post()
			.uri(tokenUri)
			.contentType(MediaType.APPLICATION_FORM_URLENCODED)
			.body(form)
			.retrieve()
			.body(Map.class);
		String token = response == null ? null : text(response.get("access_token"));
		if (token == null || token.isBlank()) {
			throw new PushSendException("Google không trả access token cho service account.");
		}
		long expiresIn = response.get("expires_in") instanceof Number number ? number.longValue() : 3600L;
		cachedToken = token;
		// Trừ 60 giây để không dùng token đúng lúc hết hạn.
		cachedUntil = now.plusSeconds(Math.max(30, expiresIn - 60));
		return cachedToken;
	}

	/** JWT ký RS256 gửi lên Google. Tách riêng để test được chữ ký. */
	String buildAssertion(Instant now) {
		long iat = now.getEpochSecond();
		Map<String, Object> header = new LinkedHashMap<>();
		header.put("alg", "RS256");
		header.put("typ", "JWT");
		Map<String, Object> claims = new LinkedHashMap<>();
		claims.put("iss", clientEmail);
		claims.put("scope", SCOPE);
		claims.put("aud", tokenUri);
		claims.put("iat", iat);
		claims.put("exp", iat + 3600);
		try {
			String signingInput = base64Url(mapper.writeValueAsString(header).getBytes(StandardCharsets.UTF_8)) + "."
					+ base64Url(mapper.writeValueAsString(claims).getBytes(StandardCharsets.UTF_8));
			Signature signature = Signature.getInstance("SHA256withRSA");
			signature.initSign(privateKey);
			signature.update(signingInput.getBytes(StandardCharsets.US_ASCII));
			return signingInput + "." + base64Url(signature.sign());
		}
		catch (Exception ex) {
			throw new PushSendException("Không ký được JWT cho Firebase: " + ex.getMessage(), ex);
		}
	}

	private static String text(Object value) {
		return value == null ? null : value.toString();
	}

	private static String base64Url(byte[] bytes) {
		return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
	}

	private static PrivateKey parsePrivateKey(String pem) throws Exception {
		String base64 = pem.replace("-----BEGIN PRIVATE KEY-----", "")
			.replace("-----END PRIVATE KEY-----", "")
			.replaceAll("\\s", "");
		byte[] der = Base64.getDecoder().decode(base64);
		return KeyFactory.getInstance("RSA").generatePrivate(new PKCS8EncodedKeySpec(der));
	}
}
