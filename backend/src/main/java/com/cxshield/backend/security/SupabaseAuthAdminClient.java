package com.cxshield.backend.security;

import java.util.Map;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import com.cxshield.backend.common.ApiException;
import com.cxshield.backend.config.CxShieldProperties;

/**
 * Gọi GoTrue Admin API để đặt lại mật khẩu sau khi người dùng đã xác thực OTP khôi phục.
 * Chỉ dùng service_role, không lộ ra client.
 */
@Component
public class SupabaseAuthAdminClient {

	private final RestClient client;
	private final boolean enabled;
	private final String apiKey;

	@Autowired
	public SupabaseAuthAdminClient(CxShieldProperties properties) {
		this(properties, RestClient.builder());
	}

	SupabaseAuthAdminClient(CxShieldProperties properties, RestClient.Builder builder) {
		CxShieldProperties.Supabase supabase = properties.supabase();
		String key = supabase.serviceRoleKey() == null ? "" : supabase.serviceRoleKey();
		String publishable = supabase.publishableKey() == null ? "" : supabase.publishableKey();
		this.apiKey = publishable.isBlank() ? key : publishable;
		this.enabled = !key.isBlank();
		this.client = builder.baseUrl(supabase.url() + "/auth/v1")
			.defaultHeader("apikey", key)
			.defaultHeader(HttpHeaders.AUTHORIZATION, "Bearer " + key)
			.build();
	}

	public boolean isEnabled() {
		return enabled;
	}

	/**
	 * Kiểm tra mật khẩu hiện tại bằng GoTrue token endpoint, rồi đăng xuất ngay phiên tạm
	 * để không tạo thêm phiên đăng nhập cho người dùng.
	 */
	public boolean verifyPassword(String email, String password) {
		if (!enabled || email == null || email.isBlank() || password == null || password.isEmpty()) {
			return false;
		}
		try {
			@SuppressWarnings("unchecked")
			Map<String, Object> session = client.post()
				.uri("/token?grant_type=password")
				.header("apikey", apiKey)
				.header(HttpHeaders.AUTHORIZATION, "Bearer " + apiKey)
				.contentType(MediaType.APPLICATION_JSON)
				.body(Map.of("email", email, "password", password))
				.retrieve()
				.body(Map.class);
			Object accessToken = session == null ? null : session.get("access_token");
			if (accessToken == null) {
				return false;
			}
			try {
				client.post()
					.uri("/logout?scope=local")
					.header("apikey", apiKey)
					.header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
					.retrieve()
					.toBodilessEntity();
			}
			catch (Exception ignored) {
				// Phiên tạm sẽ tự hết hạn; không chặn luồng đổi mật khẩu.
			}
			return true;
		}
		catch (RestClientResponseException ex) {
			return false;
		}
	}

	public void updatePassword(UUID userId, String newPassword) {
		if (!enabled) {
			throw new IllegalStateException("Supabase service role chưa được cấu hình.");
		}
		try {
			client.put()
				.uri("/admin/users/{id}", userId)
				.contentType(MediaType.APPLICATION_JSON)
				.body(Map.of("password", newPassword))
				.retrieve()
				.toBodilessEntity();
		}
		catch (Exception ex) {
			throw new ApiException(HttpStatus.BAD_GATEWAY, "PASSWORD_UPDATE_FAILED",
					"Không đặt lại được mật khẩu. Vui lòng thử lại sau.");
		}
	}

}
