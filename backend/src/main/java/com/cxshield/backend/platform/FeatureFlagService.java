package com.cxshield.backend.platform;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;

import com.cxshield.backend.account.AccountRepository;
import com.cxshield.backend.account.AccountRepository.MembershipRow;
import com.cxshield.backend.audit.AuditLogService;
import com.cxshield.backend.common.ApiException;
import com.cxshield.backend.supabase.SupabaseException;
import com.cxshield.backend.platform.FeatureFlagRepository.FlagRow;
import com.cxshield.backend.platform.FeatureFlagRepository.OverrideRow;
import com.cxshield.backend.platform.TenantAdminRepository.BusinessRow;
import com.cxshield.backend.support.PlatformAdminRepository;

/**
 * D6-12 / E36.3 — cờ tính năng theo gói hoặc theo từng cơ sở.
 *
 * <p>
 * Thứ tự áp dụng cho một cơ sở: ghi đè theo cơ sở → ghi đè theo gói → giá trị mặc
 * định của cờ. Nhờ vậy có thể mở thử một tính năng cho vài khách chọn lọc mà
 * không phát hành phiên bản riêng, và tắt lại ngay khi có sự cố.
 */
@Service
public class FeatureFlagService {

	private static final Pattern KEY_PATTERN = Pattern.compile("^[a-z][a-z0-9_]{1,63}$");

	private static final int MAX_DESCRIPTION = 500;

	private static final int MAX_REASON = 500;

	private final PlatformAdminRepository adminRepository;

	private final FeatureFlagRepository repository;

	private final TenantAdminRepository tenantRepository;

	private final AccountRepository accountRepository;

	private final AuditLogService auditLogService;

	private final Clock clock;

	@Autowired
	public FeatureFlagService(PlatformAdminRepository adminRepository, FeatureFlagRepository repository,
			TenantAdminRepository tenantRepository, AccountRepository accountRepository,
			AuditLogService auditLogService) {
		this(adminRepository, repository, tenantRepository, accountRepository, auditLogService, Clock.systemUTC());
	}

	FeatureFlagService(PlatformAdminRepository adminRepository, FeatureFlagRepository repository,
			TenantAdminRepository tenantRepository, AccountRepository accountRepository,
			AuditLogService auditLogService, Clock clock) {
		this.adminRepository = adminRepository;
		this.repository = repository;
		this.tenantRepository = tenantRepository;
		this.accountRepository = accountRepository;
		this.auditLogService = auditLogService;
		this.clock = clock;
	}

	public List<FlagView> list(Jwt jwt) {
		requireAccess(jwt);
		try {
			return buildViews();
		}
		catch (SupabaseException ex) {
			throw migrationRequired(ex);
		}
	}

	private List<FlagView> buildViews() {
		List<FlagRow> flags = repository.findAll();
		List<OverrideRow> overrides = repository.findOverrides();
		Map<UUID, String> businessNames = new HashMap<>();
		for (BusinessRow business : tenantRepository.findAllBusinesses()) {
			businessNames.put(business.id(), business.label());
		}
		return flags.stream()
			.map(flag -> new FlagView(flag.id(), flag.key(), flag.description(), flag.isDefaultOn(),
					overrides.stream()
						.filter(row -> flag.id().equals(row.flagId()))
						.map(row -> new OverrideView(row.id(), row.planId(), row.businessId(),
								row.businessId() == null ? null : businessNames.get(row.businessId()), row.isEnabled(),
								row.reason(), row.createdAt()))
						.toList()))
			.toList();
	}

	public FlagView create(Jwt jwt, CreateRequest request) {
		requireAccess(jwt);
		String key = request == null || request.key() == null ? "" : request.key().trim().toLowerCase(Locale.ROOT);
		if (!KEY_PATTERN.matcher(key).matches()) {
			throw ApiException.badRequest("INVALID_FLAG_KEY",
					"Khóa cờ phải bắt đầu bằng chữ thường và chỉ gồm a-z, 0-9, dấu gạch dưới (2–64 ký tự).");
		}
		if (repository.findByKey(key).isPresent()) {
			throw ApiException.conflict("FLAG_KEY_EXISTS", "Khóa cờ này đã tồn tại.");
		}
		String description = description(request.description());
		OffsetDateTime now = OffsetDateTime.now(clock);
		FlagRow saved = repository.insert(new FlagRow(UUID.randomUUID(), key, description,
				request.defaultOn() != null && request.defaultOn(), now, now));
		// SCRUM-588: tạo cờ cũng phải có nhật ký, không chỉ ghi đè theo cơ sở.
		auditLogService.recordPlatform(userId(jwt), "PLATFORM_ADMIN", "CREATE", "FEATURE_FLAG", saved.id().toString(),
				null, Map.of("key", key, "default_on", saved.isDefaultOn()), null);
		return new FlagView(saved.id(), saved.key(), saved.description(), saved.isDefaultOn(), List.of());
	}

	public FlagView update(Jwt jwt, UUID flagId, UpdateRequest request) {
		requireAccess(jwt);
		FlagRow flag = requireFlag(flagId);
		Map<String, Object> values = new LinkedHashMap<>();
		if (request != null && request.description() != null) {
			values.put("description", description(request.description()));
		}
		if (request != null && request.defaultOn() != null) {
			values.put("default_on", request.defaultOn());
		}
		if (values.isEmpty()) {
			throw ApiException.badRequest("NOTHING_TO_UPDATE", "Không có thay đổi nào để lưu.");
		}
		values.put("updated_at", OffsetDateTime.now(clock).toString());
		repository.update(flag.id(), values);
		auditLogService.recordPlatform(userId(jwt), "PLATFORM_ADMIN", "UPDATE", "FEATURE_FLAG", flag.id().toString(),
				null, values, null);
		return view(flag.id());
	}

	/** Đặt hoặc cập nhật ghi đè cho đúng một cơ sở hoặc đúng một gói. */
	public FlagView setOverride(Jwt jwt, UUID flagId, OverrideRequest request) {
		requireAccess(jwt);
		FlagRow flag = requireFlag(flagId);
		if (request == null || request.enabled() == null) {
			throw ApiException.badRequest("ENABLED_REQUIRED", "Vui lòng chọn bật hoặc tắt tính năng.");
		}
		boolean hasBusiness = request.businessId() != null;
		boolean hasPlan = request.planId() != null;
		if (hasBusiness == hasPlan) {
			throw ApiException.badRequest("OVERRIDE_TARGET_REQUIRED",
					"Mỗi ghi đè chỉ nhắm tới một cơ sở hoặc một gói.");
		}
		String reason = reason(request.reason());
		UUID actor = userId(jwt);
		Optional<OverrideRow> existing = repository.findOverride(flagId, request.businessId(), request.planId());
		if (existing.isPresent()) {
			Map<String, Object> values = new LinkedHashMap<>();
			values.put("enabled", request.enabled());
			values.put("reason", reason);
			repository.updateOverride(existing.get().id(), values);
		}
		else {
			repository.insertOverride(new OverrideRow(UUID.randomUUID(), flagId, request.planId(), request.businessId(),
					request.enabled(), reason, actor, OffsetDateTime.now(clock)));
		}
		if (hasBusiness) {
			Map<String, Object> after = new LinkedHashMap<>();
			after.put("flag", flag.key());
			after.put("enabled", request.enabled());
			auditLogService.record(request.businessId(), actor, "PLATFORM_ADMIN", "UPDATE", "FEATURE_FLAG",
					flagId.toString(), null, null, after, reason);
		}
		else {
			// SCRUM-588: ghi đè theo gói cũng là thay đổi cấu hình, phải có nhật ký.
			Map<String, Object> after = new LinkedHashMap<>();
			after.put("flag", flag.key());
			after.put("plan_id", request.planId());
			after.put("enabled", request.enabled());
			auditLogService.recordPlatform(actor, "PLATFORM_ADMIN", "UPDATE", "FEATURE_FLAG", flagId.toString(), null,
					after, reason);
		}
		return view(flagId);
	}

	public void removeOverride(Jwt jwt, UUID overrideId) {
		requireAccess(jwt);
		OverrideRow row = repository.findOverrideById(overrideId)
			.orElseThrow(() -> ApiException.notFound("OVERRIDE_NOT_FOUND", "Không tìm thấy ghi đè này."));
		repository.deleteOverride(overrideId);
		if (row.businessId() != null) {
			auditLogService.record(row.businessId(), userId(jwt), "PLATFORM_ADMIN", "UPDATE", "FEATURE_FLAG",
					row.flagId().toString(), null, null, Map.of("override", "removed"), null);
		}
		else {
			auditLogService.recordPlatform(userId(jwt), "PLATFORM_ADMIN", "UPDATE", "FEATURE_FLAG",
					row.flagId().toString(), null,
					Map.of("override", "removed", "plan_id", String.valueOf(row.planId())), null);
		}
	}

	/**
	 * Cờ hiệu lực cho cơ sở của người đang đăng nhập — dùng cho ứng dụng khách.
	 * Người dùng chưa thuộc cơ sở nào chỉ nhận giá trị mặc định.
	 */
	public Map<String, Boolean> effective(String token, UUID userId) {
		List<MembershipRow> memberships = accountRepository.findActiveMemberships(token, userId);
		UUID businessId = memberships.isEmpty() ? null : memberships.getFirst().businessId();
		return resolveFor(businessId);
	}

	/** Cờ hiệu lực cho một cơ sở cụ thể. */
	public Map<String, Boolean> resolveFor(UUID businessId) {
		List<FlagRow> flags = repository.findAll();
		if (flags.isEmpty()) {
			return Map.of();
		}
		List<OverrideRow> overrides = repository.findOverrides();
		UUID planId = businessId == null ? null
				: tenantRepository.findLatestSubscription(businessId).map(row -> row.planId()).orElse(null);
		Map<String, Boolean> result = new LinkedHashMap<>();
		for (FlagRow flag : flags) {
			result.put(flag.key(), resolve(flag, overrides, businessId, planId));
		}
		return result;
	}

	/**
	 * Cờ có đang bật cho một cơ sở không. Bảng cờ chưa được tạo (chưa chạy
	 * migration) thì coi như bật, để không chặn tính năng đang chạy bình thường.
	 */
	public boolean isEnabled(UUID businessId, String key) {
		if (businessId == null || key == null || key.isBlank()) {
			return true;
		}
		try {
			return resolveFor(businessId).getOrDefault(key, true);
		}
		catch (SupabaseException ex) {
			return true;
		}
	}

	private static boolean resolve(FlagRow flag, List<OverrideRow> overrides, UUID businessId, UUID planId) {
		List<OverrideRow> ofFlag = new ArrayList<>();
		for (OverrideRow row : overrides) {
			if (flag.id().equals(row.flagId())) {
				ofFlag.add(row);
			}
		}
		for (OverrideRow row : ofFlag) {
			if (businessId != null && businessId.equals(row.businessId())) {
				return row.isEnabled();
			}
		}
		for (OverrideRow row : ofFlag) {
			if (planId != null && planId.equals(row.planId())) {
				return row.isEnabled();
			}
		}
		return flag.isDefaultOn();
	}

	public void requireAccess(Jwt jwt) {
		if (!adminRepository.isPlatformAdmin(jwt)) {
			throw new ApiException(HttpStatus.FORBIDDEN, "PLATFORM_ADMIN_REQUIRED",
					"Chỉ nhân sự vận hành nền tảng mới được quản lý cờ tính năng.");
		}
	}

	/** Bảng chưa được tạo: báo rõ cần chạy migration thay vì trả lỗi 500 khó hiểu. */
	static ApiException migrationRequired(SupabaseException ex) {
		if (ex.getStatus() == 404 || "42P01".equals(ex.getCode()) || "PGRST205".equals(ex.getCode())) {
			return new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "D612_MIGRATION_REQUIRED",
					"Chưa chạy database/n6_e36_3_flags_support_access.sql nên chưa có bảng cờ tính năng.");
		}
		return new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "FLAGS_ERROR", ex.getMessage());
	}

	private FlagView view(UUID flagId) {
		return listView(requireFlag(flagId));
	}

	private FlagView listView(FlagRow flag) {
		Map<UUID, String> businessNames = new HashMap<>();
		for (BusinessRow business : tenantRepository.findAllBusinesses()) {
			businessNames.put(business.id(), business.label());
		}
		return new FlagView(flag.id(), flag.key(), flag.description(), flag.isDefaultOn(),
				repository.overridesOf(flag.id())
					.stream()
					.map(row -> new OverrideView(row.id(), row.planId(), row.businessId(),
							row.businessId() == null ? null : businessNames.get(row.businessId()), row.isEnabled(),
							row.reason(), row.createdAt()))
					.toList());
	}

	private FlagRow requireFlag(UUID flagId) {
		if (flagId == null) {
			throw ApiException.badRequest("FLAG_REQUIRED", "Vui lòng chọn cờ tính năng.");
		}
		return repository.findById(flagId)
			.orElseThrow(() -> ApiException.notFound("FLAG_NOT_FOUND", "Không tìm thấy cờ tính năng."));
	}

	private static String description(String raw) {
		if (raw == null) {
			return null;
		}
		String value = raw.trim();
		if (value.length() > MAX_DESCRIPTION) {
			throw ApiException.unprocessable("DESCRIPTION_TOO_LONG",
					"Mô tả không được vượt quá " + MAX_DESCRIPTION + " ký tự.");
		}
		return value.isEmpty() ? null : value;
	}

	private static String reason(String raw) {
		if (raw == null) {
			return null;
		}
		String value = raw.trim();
		if (value.length() > MAX_REASON) {
			throw ApiException.unprocessable("REASON_TOO_LONG", "Lý do không được vượt quá " + MAX_REASON + " ký tự.");
		}
		return value.isEmpty() ? null : value;
	}

	private static UUID userId(Jwt jwt) {
		return UUID.fromString(jwt.getSubject());
	}

	public record FlagView(UUID id, String key, String description, boolean defaultOn, List<OverrideView> overrides) {
	}

	public record OverrideView(UUID id, UUID planId, UUID businessId, String businessName, boolean enabled,
			String reason, OffsetDateTime createdAt) {
	}

	public record CreateRequest(String key, String description, Boolean defaultOn) {
	}

	public record UpdateRequest(String description, Boolean defaultOn) {
	}

	public record OverrideRequest(UUID businessId, UUID planId, Boolean enabled, String reason) {
	}
}
