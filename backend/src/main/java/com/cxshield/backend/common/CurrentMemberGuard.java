package com.cxshield.backend.common;

import java.util.UUID;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;

import com.cxshield.backend.config.SmokeTestMode;

/**
 * Chỉ cho thành viên của cơ sở xem / sửa dữ liệu khi repository đọc bằng service role (bỏ qua RLS),
 * ví dụ mẫu in và đơn thẻ NFC có tên, số điện thoại, địa chỉ nhận hàng.
 */
@Component
public class CurrentMemberGuard {

	private final BranchAccessGuard guard;
	private final boolean smokeMode;

	public CurrentMemberGuard(BranchAccessGuard guard, @Autowired(required = false) SmokeTestMode smokeTestMode) {
		this.guard = guard;
		this.smokeMode = smokeTestMode != null && smokeTestMode.isEnabled();
	}

	public void requireMember(UUID businessId) {
		if (smokeMode) {
			return;
		}
		Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
		if (businessId == null || authentication == null || !(authentication.getPrincipal() instanceof Jwt jwt)) {
			throw ApiException.forbidden("Bạn không thuộc cơ sở này hoặc không có quyền truy cập.");
		}
		guard.requireMember(jwt.getTokenValue(), UUID.fromString(jwt.getSubject()), businessId, null);
	}

}
