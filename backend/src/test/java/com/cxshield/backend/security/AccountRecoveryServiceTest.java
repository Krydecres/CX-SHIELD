package com.cxshield.backend.security;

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
	private SupabaseAuthAdminClient authAdmin;

	@Mock
	private RecoverySmsSender smsSender;

	private RecoveryCodeRepository repository;
	private AccountRecoveryService service;
	private final UUID userId = UUID.randomUUID();
	private final String email = "owner@nhakhoa.vn";

	@BeforeEach
	void setUp() {
		repository = new RecoveryCodeRepository(null, true);
		repository.registerUser(userId, email, "0901234567");
		service = new AccountRecoveryService(repository, authAdmin, smsSender, new SecureRandom(), CLOCK);
	}

	@Test
	void sendsSmsOtpAndResetsPassword() {
		when(smsSender.isConfigured()).thenReturn(true);
		doNothing().when(smsSender).send(anyString(), anyString());

		RecoveryChannelResponse channel = service.requestCode(email);

		assertThat(channel.accepted()).isTrue();
		assertThat(channel.channel()).isEqualTo("SMS");
		assertThat(channel.maskedPhone()).isEqualTo("***567");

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
	void fallsBackToEmailWhenUserHasNoPhone() {
		repository.registerUser(UUID.randomUUID(), "nophone@nhakhoa.vn", null);

		RecoveryChannelResponse channel = service.requestCode("nophone@nhakhoa.vn");

		assertThat(channel.channel()).isEqualTo("EMAIL");
		assertThat(channel.maskedPhone()).isNull();
	}

	@Test
	void unknownEmailDoesNotRevealAccountExistence() {
		RecoveryChannelResponse channel = service.requestCode("missing@nhakhoa.vn");

		assertThat(channel.accepted()).isTrue();
		assertThat(channel.channel()).isEqualTo("EMAIL");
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
			.hasMessageContaining("8 đến 72");
		assertThatThrownBy(() -> service.verifyAndReset(email, "123456", "onlyletters"))
			.isInstanceOf(ApiException.class)
			.hasMessageContaining("chữ và số");
	}

}
