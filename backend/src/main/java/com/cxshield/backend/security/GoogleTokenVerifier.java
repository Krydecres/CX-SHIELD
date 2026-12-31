package com.cxshield.backend.security;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import com.cxshield.backend.common.ApiException;

/**
 * Hỏi Google xem token đăng nhập có thật không, và chỉ nhận token cấp cho chính app này. Thiếu bước kiểm tra
 * {@code aud} thì token lấy từ một app Google bất kỳ cũng đăng nhập được vào tài khoản của người khác.
 */
@Component
public class GoogleTokenVerifier {

	private final RestClient client;
	private final List<String> clientIds;

	@Autowired
	public GoogleTokenVerifier(@Value("${cxshield.auth.google-client-ids:}") String clientIds) {
		this(clientIds, RestClient.builder());
	}

	GoogleTokenVerifier(String clientIds, RestClient.Builder builder) {
		this.clientIds = Arrays.stream(clientIds.split(",")).map(String::trim).filter(id -> !id.isEmpty()).toList();
		this.client = builder.build();
	}

	public record GoogleUser(String email, String name) {
	}

	public GoogleUser verify(String idToken, String accessToken) {
		if (idToken != null && !idToken.isBlank()) {
			Map<?, ?> info = get("https://oauth2.googleapis.com/tokeninfo?id_token={token}", idToken, null);
			return requireOwnApp(info, info);
		}
		if (accessToken != null && !accessToken.isBlank()) {
			Map<?, ?> info = get("https://oauth2.googleapis.com/tokeninfo?access_token={token}", accessToken, null);
			requireOwnApp(info, info);
			return requireOwnApp(info, get("https://www.googleapis.com/oauth2/v3/userinfo", null, accessToken));
		}
		throw ApiException.badRequest("GOOGLE_TOKEN_REQUIRED", "Thiếu Google idToken hoặc accessToken.");
	}

	private GoogleUser requireOwnApp(Map<?, ?> tokenInfo, Map<?, ?> profile) {
		Object email = profile.get("email");
		if (!isOwnClient(String.valueOf(tokenInfo.get("aud"))) || email == null
				|| !"true".equals(String.valueOf(profile.get("email_verified")))) {
			throw invalid();
		}
		Object name = profile.get("name");
		return new GoogleUser(email.toString(), name == null ? null : name.toString());
	}

	/**
	 * Web, Android và iOS có client ID khác nhau nhưng cùng số dự án Google Cloud đứng trước dấu gạch,
	 * nên nhận mọi client thuộc dự án của nhóm.
	 */
	private boolean isOwnClient(String audience) {
		return clientIds.stream()
			.anyMatch(id -> id.equals(audience)
					|| (id.contains("-") && audience.startsWith(id.substring(0, id.indexOf('-') + 1))));
	}

	private Map<?, ?> get(String url, String token, String bearer) {
		try {
			RestClient.RequestHeadersSpec<?> request = token == null ? client.get().uri(url) : client.get().uri(url, token);
			if (bearer != null) {
				request.header("Authorization", "Bearer " + bearer);
			}
			Map<?, ?> body = request.retrieve().body(Map.class);
			if (body == null) {
				throw invalid();
			}
			return body;
		}
		catch (ResourceAccessException ex) {
			throw new ApiException(HttpStatus.BAD_GATEWAY, "GOOGLE_UNAVAILABLE",
					"Không kết nối được Google. Vui lòng thử lại.");
		}
		catch (RestClientException ex) {
			throw invalid();
		}
	}

	private static ApiException invalid() {
		return new ApiException(HttpStatus.UNAUTHORIZED, "INVALID_GOOGLE_TOKEN", "Google token không hợp lệ.");
	}

}
