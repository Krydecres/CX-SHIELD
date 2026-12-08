package com.cxshield.backend.mobile;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.lenient;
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
import org.springframework.security.oauth2.jwt.Jwt;

import com.cxshield.backend.common.ApiException;
import com.cxshield.backend.mobile.PushDeviceService.RegisterRequest;

@ExtendWith(MockitoExtension.class)
class PushDeviceServiceTest {

	@Mock
	private Jwt jwt;

	private PushDeviceRepository repository;
	private PushDeviceService service;
	private final UUID userId = UUID.randomUUID();

	@BeforeEach
	void setUp() {
		Clock clock = Clock.fixed(Instant.parse("2026-12-08T10:00:00Z"), ZoneOffset.UTC);
		repository = new PushDeviceRepository(null, true);
		service = new PushDeviceService(repository, clock);
		lenient().when(jwt.getSubject()).thenReturn(userId.toString());
	}

	@Test
	void registerStoresDeviceWithoutPushToken() {
		var device = service.register(jwt, new RegisterRequest("install-1", "android", null, "0.1.0"));

		assertThat(device.platform()).isEqualTo("ANDROID");
		assertThat(device.hasPushToken()).isFalse();
		assertThat(service.list(jwt)).hasSize(1);
	}

	@Test
	void registerTwiceUpdatesTheSameDevice() {
		service.register(jwt, new RegisterRequest("install-1", "ANDROID", null, "0.1.0"));
		var updated = service.register(jwt, new RegisterRequest("install-1", "ANDROID", "fcm-token", "0.1.1"));

		assertThat(service.list(jwt)).hasSize(1);
		assertThat(updated.hasPushToken()).isTrue();
		assertThat(updated.appVersion()).isEqualTo("0.1.1");
	}

	@Test
	void registerKeepsExistingTokenWhenRequestOmitsIt() {
		service.register(jwt, new RegisterRequest("install-1", "IOS", "fcm-token", "0.1.0"));
		var device = service.register(jwt, new RegisterRequest("install-1", "IOS", null, "0.1.2"));

		assertThat(device.hasPushToken()).isTrue();
	}

	@Test
	void revokeRemovesDeviceFromActiveList() {
		service.register(jwt, new RegisterRequest("install-1", "ANDROID", null, "0.1.0"));

		service.revoke(jwt, "install-1");

		assertThat(service.list(jwt)).isEmpty();
	}

	@Test
	void revokeUnknownDeviceIsNotFound() {
		assertThatThrownBy(() -> service.revoke(jwt, "missing"))
			.isInstanceOf(ApiException.class)
			.hasMessageContaining("Không tìm thấy thiết bị");
	}

	@Test
	void invalidPlatformIsRejected() {
		assertThatThrownBy(() -> service.register(jwt, new RegisterRequest("install-1", "BLACKBERRY", null, null)))
			.hasMessageContaining("ANDROID, IOS hoặc WEB");
	}

	@Test
	void missingDeviceIdIsRejected() {
		assertThatThrownBy(() -> service.register(jwt, new RegisterRequest(" ", "ANDROID", null, null)))
			.hasMessageContaining("Thiếu mã thiết bị");
	}
}
