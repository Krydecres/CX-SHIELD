package com.cxshield.backend.security;

import java.util.List;
import java.util.Map;

import org.springframework.security.oauth2.jwt.Jwt;

/**
 * Đọc nhà cung cấp đăng nhập từ JWT Supabase.
 * app_metadata.provider là nguồn chính; amr là fallback cho token cũ/SSO.
 */
final class SsoClaims {

	private SsoClaims() {
	}

	static String authProvider(Jwt jwt) {
		Object appMetadata = jwt.getClaim("app_metadata");
		if (appMetadata instanceof Map<?, ?> map) {
			Object provider = map.get("provider");
			if (provider != null && !provider.toString().isBlank()) {
				return provider.toString();
			}
		}
		Object amr = jwt.getClaim("amr");
		if (amr instanceof List<?> methods) {
			for (Object item : methods) {
				if (item instanceof Map<?, ?> method && method.get("method") != null) {
					String value = method.get("method").toString().toLowerCase();
					if (value.contains("oauth")) {
						return "google";
					}
				}
			}
		}
		return null;
	}

}
