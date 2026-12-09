package com.cxshield.backend.mobile;

import java.time.OffsetDateTime;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Repository;

import com.cxshield.backend.config.SmokeTestMode;
import com.cxshield.backend.supabase.SupabaseAdminClient;
import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/** Kho thiết bị di động (E35.1 / SCRUM-475 · bảng push_devices). */
@Repository
public class PushDeviceRepository {

	private static final ParameterizedTypeReference<List<DeviceRow>> DEVICES = new ParameterizedTypeReference<>() {
	};

	private final SupabaseAdminClient supabase;
	private final boolean smokeMode;
	private final Map<String, DeviceRow> store = new ConcurrentHashMap<>();
	private Boolean deviceIdSupported;

	public PushDeviceRepository() {
		this(null, true);
	}

	@Autowired
	public PushDeviceRepository(SupabaseAdminClient supabase,
			@Autowired(required = false) SmokeTestMode smokeTestMode) {
		this(supabase, smokeTestMode != null && smokeTestMode.isEnabled());
	}

	PushDeviceRepository(SupabaseAdminClient supabase, boolean smokeMode) {
		this.supabase = supabase;
		this.smokeMode = smokeMode || supabase == null || !supabase.isEnabled();
	}

	/**
	 * E35.1 bổ sung cột device_id bằng database/n6_e35_mobile_app.sql.
	 * Chưa chạy migration thì API vẫn trả lỗi rõ ràng thay vì ghi sai dữ liệu.
	 */
	public boolean supportsDeviceId() {
		if (smokeMode) {
			return true;
		}
		if (deviceIdSupported == null) {
			try {
				supabase.select("push_devices", Map.of("select", "id,device_id", "limit", "1"), DEVICES);
				deviceIdSupported = Boolean.TRUE;
			}
			catch (Exception e) {
				deviceIdSupported = Boolean.FALSE;
			}
		}
		return deviceIdSupported;
	}

	public List<DeviceRow> findActive(UUID userId) {
		if (smokeMode) {
			return store.values()
				.stream()
				.filter(d -> userId.equals(d.userId()))
				.filter(d -> d.revokedAt() == null)
				.sorted(Comparator.comparing(DeviceRow::lastActiveAt, Comparator.nullsLast(Comparator.reverseOrder())))
				.toList();
		}
		Map<String, String> query = new LinkedHashMap<>();
		query.put("select", "*");
		query.put("user_id", "eq." + userId);
		query.put("order", "last_active_at.desc");
		if (supportsDeviceId()) {
			query.put("revoked_at", "is.null");
		}
		return supabase.select("push_devices", query, DEVICES);
	}

	public Optional<DeviceRow> findByDeviceId(UUID userId, String deviceId) {
		if (smokeMode) {
			return Optional.ofNullable(store.get(key(userId, deviceId)));
		}
		return supabase
			.select("push_devices", Map.of("select", "*", "user_id", "eq." + userId, "device_id", "eq." + deviceId),
					DEVICES)
			.stream()
			.findFirst();
	}

	/** Ghi nhận thiết bị: cập nhật dòng cũ của cùng máy, hoặc thêm dòng mới. */
	public DeviceRow save(DeviceRow row) {
		if (smokeMode) {
			store.put(key(row.userId(), row.deviceId()), row);
			return row;
		}
		Map<String, Object> body = new LinkedHashMap<>();
		body.put("platform", row.platform());
		body.put("push_token", row.pushToken());
		body.put("app_version", row.appVersion());
		body.put("last_active_at", row.lastActiveAt().toString());
		body.put("revoked_at", null);
		if (row.id() != null) {
			supabase.update("push_devices", Map.of("id", "eq." + row.id()), body);
			return row;
		}
		body.put("id", UUID.randomUUID());
		body.put("user_id", row.userId());
		body.put("device_id", row.deviceId());
		return supabase.insert("push_devices", body, DEVICES).getFirst();
	}

	public boolean revoke(UUID userId, String deviceId, OffsetDateTime now) {
		if (smokeMode) {
			DeviceRow old = store.get(key(userId, deviceId));
			if (old == null || old.revokedAt() != null) {
				return false;
			}
			store.put(key(userId, deviceId), new DeviceRow(old.id(), old.userId(), old.deviceId(), old.platform(),
					null, old.appVersion(), old.lastActiveAt(), now));
			return true;
		}
		Optional<DeviceRow> found = findByDeviceId(userId, deviceId);
		if (found.isEmpty() || found.get().revokedAt() != null) {
			return false;
		}
		supabase.update("push_devices", Map.of("id", "eq." + found.get().id()), revokedBody(now));
		return true;
	}

	/**
	 * Thu hồi một dòng thiết bị theo khoá chính.
	 *
	 * <p>
	 * Dùng khi FCM báo token không còn hiệu lực: giữ dòng lại để đối soát nhưng
	 * xoá token, nên nhịp đẩy không thử lại mãi một token đã chết.
	 */
	public boolean revokeById(UUID id, OffsetDateTime now) {
		if (id == null) {
			return false;
		}
		if (smokeMode) {
			for (Map.Entry<String, DeviceRow> entry : store.entrySet()) {
				DeviceRow old = entry.getValue();
				if (id.equals(old.id())) {
					entry.setValue(new DeviceRow(old.id(), old.userId(), old.deviceId(), old.platform(), null,
							old.appVersion(), old.lastActiveAt(), now));
					return true;
				}
			}
			return false;
		}
		supabase.update("push_devices", Map.of("id", "eq." + id), revokedBody(now));
		return true;
	}

	/**
	 * Thân PATCH khi thu hồi: đánh dấu thời điểm và xoá token.
	 *
	 * <p>
	 * Phải dùng map cho phép giá trị {@code null} — {@code Map.of} ném
	 * {@link NullPointerException}, và token cần được đặt về NULL thật sự để
	 * nhịp đẩy bỏ qua thiết bị này.
	 */
	private static Map<String, Object> revokedBody(OffsetDateTime now) {
		Map<String, Object> body = new LinkedHashMap<>();
		body.put("revoked_at", now.toString());
		body.put("push_token", null);
		return body;
	}

	private static String key(UUID userId, String deviceId) {
		return userId + "|" + deviceId;
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record DeviceRow(UUID id, @JsonAlias("user_id") UUID userId, @JsonAlias("device_id") String deviceId,
			String platform, @JsonAlias("push_token") String pushToken, @JsonAlias("app_version") String appVersion,
			@JsonAlias("last_active_at") OffsetDateTime lastActiveAt,
			@JsonAlias("revoked_at") OffsetDateTime revokedAt) {
	}
}
