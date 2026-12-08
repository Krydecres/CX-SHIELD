package com.cxshield.backend.mobile;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;

import com.cxshield.backend.common.ApiException;
import com.cxshield.backend.mobile.PushDeviceRepository.DeviceRow;

/**
 * E35.1 / SCRUM-475 — thiết bị di động của người dùng.
 *
 * <p>
 * App đăng ký thiết bị ngay sau khi đăng nhập để nền tảng biết máy nào đang dùng
 * bản di động. Push token FCM/APNs do E35.2 cấp sau và được ghi vào đúng dòng này,
 * nên trước E35.2 thiết bị vẫn hợp lệ dù chưa có token.
 */
@Service
public class PushDeviceService {

	private static final Set<String> PLATFORMS = Set.of("ANDROID", "IOS", "WEB");

	private static final int MAX_DEVICE_ID = 128;

	private static final int MAX_TOKEN = 512;

	private static final int MAX_APP_VERSION = 32;

	private final PushDeviceRepository repository;

	private final Clock clock;

	@Autowired
	public PushDeviceService(PushDeviceRepository repository) {
		this(repository, Clock.systemUTC());
	}

	PushDeviceService(PushDeviceRepository repository, Clock clock) {
		this.repository = repository;
		this.clock = clock;
	}

	public List<DeviceView> list(Jwt jwt) {
		return repository.findActive(userId(jwt)).stream().map(PushDeviceService::view).toList();
	}

	public DeviceView register(Jwt jwt, RegisterRequest request) {
		if (!repository.supportsDeviceId()) {
			throw ApiException.badRequest("MOBILE_MIGRATION_REQUIRED",
					"Chưa chạy database/n6_e35_mobile_app.sql nên chưa đăng ký được thiết bị.");
		}
		UUID userId = userId(jwt);
		String deviceId = text(request == null ? null : request.deviceId(), MAX_DEVICE_ID, "DEVICE_ID_REQUIRED",
				"Thiếu mã thiết bị.");
		String platform = platform(request == null ? null : request.platform());
		String pushToken = optionalText(request == null ? null : request.pushToken(), MAX_TOKEN);
		String appVersion = optionalText(request == null ? null : request.appVersion(), MAX_APP_VERSION);

		OffsetDateTime now = OffsetDateTime.now(clock);
		DeviceRow existing = repository.findByDeviceId(userId, deviceId).orElse(null);
		String token = pushToken != null ? pushToken : (existing == null ? null : existing.pushToken());
		DeviceRow saved = repository.save(new DeviceRow(existing == null ? null : existing.id(), userId, deviceId,
				platform, token, appVersion != null ? appVersion : (existing == null ? null : existing.appVersion()), now,
				null));
		return view(saved);
	}

	public void revoke(Jwt jwt, String deviceId) {
		String id = text(deviceId, MAX_DEVICE_ID, "DEVICE_ID_REQUIRED", "Thiếu mã thiết bị.");
		if (!repository.revoke(userId(jwt), id, OffsetDateTime.now(clock))) {
			throw ApiException.notFound("DEVICE_NOT_FOUND", "Không tìm thấy thiết bị đang hoạt động.");
		}
	}

	private static DeviceView view(DeviceRow row) {
		return new DeviceView(row.id(), row.deviceId(), row.platform(), row.appVersion(), row.lastActiveAt(),
				row.pushToken() != null && !row.pushToken().isBlank());
	}

	private static UUID userId(Jwt jwt) {
		return UUID.fromString(jwt.getSubject());
	}

	private static String platform(String raw) {
		if (raw == null || raw.isBlank()) {
			throw ApiException.badRequest("PLATFORM_REQUIRED", "Thiếu nền tảng của thiết bị.");
		}
		String platform = raw.trim().toUpperCase(Locale.ROOT);
		if (!PLATFORMS.contains(platform)) {
			throw ApiException.badRequest("INVALID_PLATFORM", "Nền tảng phải là ANDROID, IOS hoặc WEB.");
		}
		return platform;
	}

	private static String text(String raw, int max, String code, String message) {
		if (raw == null || raw.isBlank()) {
			throw ApiException.badRequest(code, message);
		}
		String value = raw.trim();
		if (value.length() > max) {
			throw ApiException.badRequest("FIELD_TOO_LONG", "Giá trị vượt quá " + max + " ký tự.");
		}
		return value;
	}

	private static String optionalText(String raw, int max) {
		if (raw == null || raw.isBlank()) {
			return null;
		}
		String value = raw.trim();
		if (value.length() > max) {
			throw ApiException.badRequest("FIELD_TOO_LONG", "Giá trị vượt quá " + max + " ký tự.");
		}
		return value;
	}

	public record DeviceView(UUID id, String deviceId, String platform, String appVersion,
			OffsetDateTime lastActiveAt, boolean hasPushToken) {
	}

	public record RegisterRequest(String deviceId, String platform, String pushToken, String appVersion) {
	}
}
