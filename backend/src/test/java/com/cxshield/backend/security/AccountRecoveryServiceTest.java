package com.cxshield.backend.security;

import com.cxshield.backend.auth.AuthService;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.cxshield.backend.common.ApiException;
import com.cxshield.backend.security.dto.SecurityDtos.RecoveryChannelResponse;

@ExtendWith(MockitoExtension.class)
class AccountRecoveryServiceTest {

	private static final Pattern CODE = Pattern.compile("\\b(\\d{6})\\b");
	private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-08T00:00:00Z"), ZoneOffset.UTC);

	@Mock
	private AuthService authAdmin;

	@Mock
	private RecoverySmsSender smsSender;

	@Mock
	private RecoveryEmailSender emailSender;

	private RecoveryCodeRepository repository;
	private AccountRecoveryService service;
	private final UUID userId = UUID.randomUUID();
	private final String email = "owner@nhakhoa.vn";

	@BeforeEach
	void setUp() {
		repository = new RecoveryCodeRepository(null, true);
		repository.registerUser(userId, email, "0901234567");
		service = new AccountRecoveryService(repository, authAdmin, smsSender, emailSender, new SecureRandom(), CLOCK);
	}

	@Test
	void sendsSmsOtpAndResetsPassword() {
		when(smsSender.isConfigured()).thenReturn(true);
		doNothing().when(smsSender).send(anyString(), anyString());

		RecoveryChannelResponse channel = service.requestCode(email);

		assertThat(channel.accepted()).isTrue();
		// Phản hồi không cho biết tài khoản có số điện thoại hay không.
		assertThat(channel.channel()).isEqualTo("EMAIL");
		assertThat(channel.maskedPhone()).isNull();
		assertThat(channel.message()).isEqualTo(AccountRecoveryService.GENERIC_MESSAGE);

		ArgumentCaptor<String> content = ArgumentCaptor.forClass(String.class);
		verify(smsSender).send(eq("0901234567"), content.capture());
		Matcher matcher = CODE.matcher(content.getValue());
		assertThat(matcher.find()).isTrue();
		String code = matcher.group(1);

		assertThat(service.verifyAndReset(email, code, "NewPass123").reset()).isTrue();
		verify(authAdmin).updatePassword(userId, "NewPass123");

		// Mã chỉ dùng một lần.
		assertThatThrownBy(() -> service.verifyAndReset(email, code, "NewPass123"))
			.isInstanceOf(ApiException.class)
			.hasMessageContaining("không đúng");
	}

	@Test
	void sendsEmailOtpWhenAccountHasNoPhone() {
		UUID noPhone = UUID.randomUUID();
		repository.registerUser(noPhone, "nophone@nhakhoa.vn", null);
		when(emailSender.isConfigured()).thenReturn(true);

		assertThat(service.requestCode("nophone@nhakhoa.vn").message()).isEqualTo(AccountRecoveryService.GENERIC_MESSAGE);

		ArgumentCaptor<String> content = ArgumentCaptor.forClass(String.class);
		verify(emailSender).send(eq("nophone@nhakhoa.vn"), anyString(), content.capture());
		Matcher matcher = CODE.matcher(content.getValue());
		assertThat(matcher.find()).isTrue();

		assertThat(service.verifyAndReset("nophone@nhakhoa.vn", matcher.group(1), "NewPass123").reset()).isTrue();
		verify(authAdmin).updatePassword(noPhone, "NewPass123");
	}

	@Test
	void unknownEmailReceivesNothing() {
		service.requestCode("missing@nhakhoa.vn");

		verify(emailSender, org.mockito.Mockito.never()).send(anyString(), anyString(), anyString());
	}

	@Test
	void responseIsIdenticalForExistingUnknownAndPhoneAccounts() {
		repository.registerUser(UUID.randomUUID(), "nophone@nhakhoa.vn", null);
		when(smsSender.isConfigured()).thenReturn(true);

		RecoveryChannelResponse withPhone = service.requestCode(email);
		RecoveryChannelResponse withoutPhone = service.requestCode("nophone@nhakhoa.vn");
		RecoveryChannelResponse unknown = service.requestCode("missing@nhakhoa.vn");

		assertThat(withoutPhone).isEqualTo(withPhone);
		assertThat(unknown).isEqualTo(withPhone);
		assertThat(withPhone.message()).isEqualTo(AccountRecoveryService.GENERIC_MESSAGE);
	}

	@Test
	void smsRequestIsSilentlySkippedBeyondAccountQuota() {
		when(smsSender.isConfigured()).thenReturn(true);
		doNothing().when(smsSender).send(anyString(), anyString());

		for (int i = 0; i < 4; i++) {
			assertThat(service.requestCode(email).accepted()).isTrue();
		}

		// Quá hạn mức chỉ ngừng gửi SMS, không báo lỗi (báo lỗi sẽ lộ email có thật).
		verify(smsSender, org.mockito.Mockito.times(3)).send(anyString(), anyString());
	}

	@Test
	void throttlesRequestsPerIp() {
		String ip = "203.0.113.9";
		for (int i = 0; i < RecoveryRequestThrottle.MAX_REQUESTS_PER_WINDOW; i++) {
			service.requestCode("missing@nhakhoa.vn", ip);
		}

		assertThatThrownBy(() -> service.requestCode("missing@nhakhoa.vn", ip)).isInstanceOf(ApiException.class)
			.hasMessageContaining("quá nhiều lần");
		// IP khác vẫn gọi được.
		assertThat(service.requestCode("missing@nhakhoa.vn", "198.51.100.7").accepted()).isTrue();
	}

	@Test
	void wrongCodeIsRejectedAndEventuallyLocked() {
		when(smsSender.isConfigured()).thenReturn(true);
		doNothing().when(smsSender).send(anyString(), anyString());
		service.requestCode(email);

		for (int i = 0; i < 5; i++) {
			assertThatThrownBy(() -> service.verifyAndReset(email, "000000", "NewPass123"))
				.isInstanceOf(ApiException.class);
		}
		assertThatThrownBy(() -> service.verifyAndReset(email, "000000", "NewPass123"))
			.isInstanceOf(ApiException.class)
			.hasMessageContaining("khoá");
	}

	@Test
	void rejectsWeakNewPassword() {
		when(smsSender.isConfigured()).thenReturn(true);
		doNothing().when(smsSender).send(anyString(), anyString());
		service.requestCode(email);

		assertThatThrownBy(() -> service.verifyAndReset(email, "123456", "short"))
			.isInstanceOf(ApiException.class)
			.hasMessageContaining("10 đến 72");
		assertThatThrownBy(() -> service.verifyAndReset(email, "123456", "onlyletters"))
			.isInstanceOf(ApiException.class)
			.hasMessageContaining("chữ hoa");
	}

}
