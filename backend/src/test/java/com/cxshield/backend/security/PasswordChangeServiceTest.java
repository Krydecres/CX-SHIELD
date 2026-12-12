package com.cxshield.backend.security;

import com.cxshield.backend.auth.AuthService;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.cxshield.backend.common.ApiException;

@ExtendWith(MockitoExtension.class)
class PasswordChangeServiceTest {

	@Mock
	private AuthService authAdmin;

	private SecurityRepository repository;
	private PasswordPolicyService policyService;
	private PasswordChangeService service;

	private final UUID userId = UUID.randomUUID();
	private final String email = "owner@nhakhoa.vn";
	private final Clock clock = Clock.fixed(Instant.parse("2026-12-08T00:00:00Z"), ZoneOffset.UTC);

	@BeforeEach
	void setUp() {
		repository = new SecurityRepository();
		policyService = new PasswordPolicyService(repository, 90, 14, clock);
		service = new PasswordChangeService(authAdmin, policyService);
	}

	@Test
	void rejectsWrongCurrentPasswordWithoutTouchingPolicy() {
		when(authAdmin.verifyPassword(email, "SaiMatKhau1")).thenReturn(false);

		assertThatThrownBy(() -> service.changePassword(email, userId, "SaiMatKhau1", "MatKhauMoi123"))
			.hasMessageContaining("hiện tại không đúng");
		verify(authAdmin, never()).updatePassword(any(), any());
	}

	@Test
	void rejectsNewPasswordEqualToCurrent() {
		when(authAdmin.verifyPassword(email, "MatKhauCu123")).thenReturn(true);

		assertThatThrownBy(() -> service.changePassword(email, userId, "MatKhauCu123", "MatKhauCu123"))
			.hasMessageContaining("phải khác mật khẩu hiện tại");
		verify(authAdmin, never()).updatePassword(any(), any());
	}

	@Test
	void rejectsWeakNewPassword() {
		when(authAdmin.verifyPassword(email, "MatKhauCu123")).thenReturn(true);

		assertThatThrownBy(() -> service.changePassword(email, userId, "MatKhauCu123", "ngan1"))
			.hasMessageContaining("10 đến 72");
		assertThatThrownBy(() -> service.changePassword(email, userId, "MatKhauCu123", "khongchuhoa123"))
			.hasMessageContaining("chữ hoa");
		verify(authAdmin, never()).updatePassword(any(), any());
	}

	@Test
	void changesPasswordAndOnlyThenMovesThePolicyAnchor() {
		when(authAdmin.verifyPassword(email, "MatKhauCu123")).thenReturn(true);
		when(authAdmin.isEnabled()).thenReturn(true);

		var policy = service.changePassword(email, userId, "MatKhauCu123", "MatKhauMoi123");

		verify(authAdmin).updatePassword(userId, "MatKhauMoi123");
		assertThatCode(() -> repository.findUserSecurity("token", userId)).doesNotThrowAnyException();
		org.assertj.core.api.Assertions.assertThat(policy.changedAt()).isNotNull();
		assertThatCode(() -> policyService.getPolicy("token", userId)).doesNotThrowAnyException();
	}

}
