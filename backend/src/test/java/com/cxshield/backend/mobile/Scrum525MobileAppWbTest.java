package com.cxshield.backend.mobile;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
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
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.jwt.Jwt;

import com.cxshield.backend.common.ApiException;
import com.cxshield.backend.mobile.PushDeviceService.RegisterRequest;

/**
 * QA White-Box Test Suite — SCRUM-525 (E35.1: App di dong cho chu co so & quan ly).
 */
@ExtendWith(MockitoExtension.class)
class Scrum525MobileAppWbTest {

	@Mock
	private Jwt jwt;

	private PushDeviceRepository repository;
	private PushDeviceService service;
	private final UUID userId = UUID.randomUUID();
	private final Clock clock = Clock.fixed(Instant.parse("2026-12-15T14:00:00Z"), ZoneOffset.UTC);

	@BeforeEach
	void setUp() {
		repository = new PushDeviceRepository(null, true);
		service = new PushDeviceService(repository, clock);
		lenient().when(jwt.getSubject()).thenReturn(userId.toString());
	}

	@Test
	void tc01_registerAllSupportedPlatformsCaseInsensitive() {
		var a = service.register(jwt, new RegisterRequest("dev-a", "android", "tok-a", "1.0.0"));
		var i = service.register(jwt, new RegisterRequest("dev-i", "iOs", null, "1.0.0"));
		var w = service.register(jwt, new RegisterRequest("dev-w", "Web", null, "1.0.0"));

		assertThat(a.platform()).isEqualTo("ANDROID");
		assertThat(a.hasPushToken()).isTrue();
		assertThat(i.platform()).isEqualTo("IOS");
		assertThat(i.hasPushToken()).isFalse();
		assertThat(w.platform()).isEqualTo("WEB");
		assertThat(service.list(jwt)).hasSize(3);
	}

	@Test
	void tc02_rejectsNullOrBlankOrOversizedDeviceId() {
		assertThatThrownBy(() -> service.register(jwt, null))
			.isInstanceOfSatisfying(ApiException.class, ex -> {
				assertThat(ex.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
				assertThat(ex.getCode()).isEqualTo("DEVICE_ID_REQUIRED");
			});
		assertThatThrownBy(() -> service.register(jwt, new RegisterRequest("   ", "ANDROID", null, "1.0")))
			.isInstanceOfSatisfying(ApiException.class, ex -> assertThat(ex.getCode()).isEqualTo("DEVICE_ID_REQUIRED"));

		String tooLong = "d".repeat(129);
		assertThatThrownBy(() -> service.register(jwt, new RegisterRequest(tooLong, "ANDROID", null, "1.0")))
			.isInstanceOfSatisfying(ApiException.class, ex -> assertThat(ex.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST));
	}

	@Test
	void tc03_rejectsUnsupportedPlatform() {
		assertThatThrownBy(() -> service.register(jwt, new RegisterRequest("dev-bad", "WINDOWS_PHONE", null, "1.0")))
			.isInstanceOfSatisfying(ApiException.class, ex -> assertThat(ex.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST));
	}

	@Test
	void tc04_rejectsRegisterWhenMobileMigrationMissing() {
		PushDeviceRepository unmigrated = mock(PushDeviceRepository.class);
		when(unmigrated.supportsDeviceId()).thenReturn(false);
		PushDeviceService unmigratedSvc = new PushDeviceService(unmigrated, clock);

		assertThatThrownBy(() -> unmigratedSvc.register(jwt, new RegisterRequest("dev-1", "ANDROID", null, "1.0")))
			.isInstanceOfSatisfying(ApiException.class, ex -> {
				assertThat(ex.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
				assertThat(ex.getCode()).isEqualTo("MOBILE_MIGRATION_REQUIRED");
			});
	}

	@Test
	void tc05_revokeRemovesOnlyCallingUsersDevice() {
		service.register(jwt, new RegisterRequest("dev-1", "ANDROID", "tok", "1.0"));
		service.register(jwt, new RegisterRequest("dev-2", "IOS", null, "1.0"));

		service.revoke(jwt, "dev-1");

		var remaining = service.list(jwt);
		assertThat(remaining).hasSize(1);
		assertThat(remaining.get(0).deviceId()).isEqualTo("dev-2");
	}

	@Test
	void tc06_devicesIsolatedBetweenDifferentUsers() {
		service.register(jwt, new RegisterRequest("shared-id", "ANDROID", "tok1", "1.0"));

		Jwt otherJwt = mock(Jwt.class);
		when(otherJwt.getSubject()).thenReturn(UUID.randomUUID().toString());
		assertThat(service.list(otherJwt)).isEmpty();
	}

}
