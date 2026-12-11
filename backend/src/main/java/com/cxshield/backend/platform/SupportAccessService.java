package com.cxshield.backend.platform;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;

import com.cxshield.backend.audit.AuditLogService;
import com.cxshield.backend.common.ApiException;
import com.cxshield.backend.supabase.SupabaseException;
import com.cxshield.backend.platform.SupportAccessRepository.GrantRow;
import com.cxshield.backend.platform.TenantAdminRepository.BusinessRow;
import com.cxshield.backend.support.PlatformAdminRepository;

/**
 * D6-12 / E36.3 — phiên đăng nhập hỗ trợ có kiểm soát.
 *
 * <p>
 * Nhân sự vận hành mở một phiên cho đúng một cơ sở, kèm lý do và thời hạn. Phiên
 * tự hết hạn theo {@code expires_at} và có thể kết thúc sớm; cả hai thao tác đều
 * ghi vào nhật ký thao tác D5-14 để chủ cơ sở truy lại được ai đã vào lúc nào.
 */
@Service
public class SupportAccessService {

	private static final int DEFAULT_MINUTES = 60;

	private static final int MIN_MINUTES = 5;

	private static final int MAX_MINUTES = 480;

	private static final int MAX_REASON = 500;

	private static final int LIST_LIMIT = 100;

	private final PlatformAdminRepository adminRepository;

	private final SupportAccessRepository repository;

	private final TenantAdminRepository tenantRepository;

	private final AuditLogService auditLogService;

	private final Clock clock;

	@Autowired
	public SupportAccessService(PlatformAdminRepository adminRepository, SupportAccessRepository repository,
			TenantAdminRepository tenantRepository, AuditLogService auditLogService) {
		this(adminRepository, repository, tenantRepository, auditLogService, Clock.systemUTC());
	}

	SupportAccessService(PlatformAdminRepository adminRepository, SupportAccessRepository repository,
			TenantAdminRepository tenantRepository, AuditLogService auditLogService, Clock clock) {
		this.adminRepository = adminRepository;
		this.repository = repository;
		this.tenantRepository = tenantRepository;
		this.auditLogService = auditLogService;
		this.clock = clock;
	}

	public List<GrantView> list(Jwt jwt, String state) {
		requireAccess(jwt);
		OffsetDateTime now = OffsetDateTime.now(clock);
		Map<UUID, String> businessNames = businessNames();
		String filter = state == null ? "" : state.trim().toUpperCase(java.util.Locale.ROOT);
		try {
			return listGrants(filter, businessNames, now);
		}
		catch (SupabaseException ex) {
			throw FeatureFlagService.migrationRequired(ex);
		}
	}

	private List<GrantView> listGrants(String filter, Map<UUID, String> businessNames, OffsetDateTime now) {
		return repository.findRecent(LIST_LIMIT)
			.stream()
			.map(row -> view(row, businessNames, now))
			.filter(view -> filter.isEmpty() || "ALL".equals(filter) || filter.equals(view.state()))
			.toList();
	}

	public GrantView grant(Jwt jwt, GrantRequest request) {
		requireAccess(jwt);
		if (request == null || request.businessId() == null) {
			throw ApiException.badRequest("BUSINESS_REQUIRED", "Vui lòng chọn cơ sở cần hỗ trợ.");
		}
		String reason = request.reason() == null ? "" : request.reason().trim();
		if (reason.length() < 5) {
			throw ApiException.badRequest("REASON_REQUIRED",
					"Vui lòng ghi lý do cụ thể (ít nhất 5 ký tự) để chủ cơ sở đối chiếu.");
		}
		if (reason.length() > MAX_REASON) {
			throw ApiException.unprocessable("REASON_TOO_LONG",
					"Lý do không được vượt quá " + MAX_REASON + " ký tự.");
		}
		UUID adminUserId = userId(jwt);
		OffsetDateTime now = OffsetDateTime.now(clock);
		BusinessRow business = tenantRepository.findBusiness(request.businessId())
			.orElseThrow(() -> ApiException.notFound("TENANT_NOT_FOUND", "Không tìm thấy cơ sở."));

		// Đã có phiên đang mở cho đúng cơ sở này: dùng lại, không tạo thêm dòng trùng.
		var active = repository.findActive(adminUserId, business.id(), now);
		if (active.isPresent()) {
			return view(active.get(), businessNames(), now);
		}

		int minutes = request.minutes() == null ? DEFAULT_MINUTES : request.minutes();
		if (minutes < MIN_MINUTES || minutes > MAX_MINUTES) {
			throw ApiException.badRequest("INVALID_DURATION",
					"Thời hạn phiên phải từ " + MIN_MINUTES + " đến " + MAX_MINUTES + " phút.");
		}

		GrantRow saved = repository.insert(new GrantRow(UUID.randomUUID(), adminUserId, business.id(),
				request.ticketId(), reason, now, now.plusMinutes(minutes), null));
		Map<String, Object> after = new LinkedHashMap<>();
		after.put("business", business.label());
		after.put("minutes", minutes);
		after.put("expires_at", saved.expiresAt().toString());
		auditLogService.record(business.id(), adminUserId, "PLATFORM_ADMIN", "CREATE", "SUPPORT_ACCESS",
				saved.id().toString(), null, null, after, reason);
		return view(saved, businessNames(), now);
	}

	public GrantView end(Jwt jwt, UUID grantId) {
		requireAccess(jwt);
		GrantRow row = repository.findById(grantId)
			.orElseThrow(() -> ApiException.notFound("GRANT_NOT_FOUND", "Không tìm thấy phiên hỗ trợ."));
		if (!row.adminUserId().equals(userId(jwt))) {
			throw new ApiException(HttpStatus.FORBIDDEN, "NOT_GRANT_OWNER",
					"Chỉ người đã mở phiên này mới được kết thúc nó.");
		}
		OffsetDateTime now = OffsetDateTime.now(clock);
		if (row.endedAt() == null) {
			repository.end(grantId, now);
			auditLogService.record(row.businessId(), userId(jwt), "PLATFORM_ADMIN", "REVOKE", "SUPPORT_ACCESS",
					grantId.toString(), null, null, Map.of("ended_at", now.toString()), "Kết thúc phiên hỗ trợ");
			row = repository.findById(grantId).orElse(row);
		}
		return view(row, businessNames(), now);
	}

	/**
	 * Vào cơ sở dưới quyền hỗ trợ: chỉ chấp nhận phiên còn hiệu lực của chính người
	 * gọi, ghi nhật ký một lần rồi trả về cơ sở để giao diện chuyển sang.
	 */
	public Map<String, Object> enter(Jwt jwt, UUID grantId) {
		requireAccess(jwt);
		if (grantId == null) {
			throw ApiException.badRequest("GRANT_REQUIRED", "Vui lòng chọn phiên hỗ trợ.");
		}
		GrantRow row = repository.findById(grantId)
			.orElseThrow(() -> ApiException.notFound("GRANT_NOT_FOUND", "Không tìm thấy phiên hỗ trợ."));
		if (!row.adminUserId().equals(userId(jwt))) {
			throw new ApiException(HttpStatus.FORBIDDEN, "NOT_GRANT_OWNER",
					"Chỉ người đã mở phiên này mới được vào cơ sở.");
		}
		OffsetDateTime now = OffsetDateTime.now(clock);
		if (row.endedAt() != null || !row.expiresAt().isAfter(now)) {
			throw new ApiException(HttpStatus.FORBIDDEN, "GRANT_NOT_ACTIVE",
					"Phiên hỗ trợ đã kết thúc hoặc hết hạn, vui lòng mở phiên mới.");
		}
		BusinessRow business = tenantRepository.findBusiness(row.businessId())
			.orElseThrow(() -> ApiException.notFound("TENANT_NOT_FOUND", "Không tìm thấy cơ sở."));
		auditLogService.record(row.businessId(), userId(jwt), "PLATFORM_ADMIN", "LOGIN", "SUPPORT_ACCESS",
				row.id().toString(), null, null, Map.of("expires_at", row.expiresAt().toString()), row.reason());
		Map<String, Object> result = new LinkedHashMap<>();
		result.put("grantId", row.id());
		result.put("businessId", row.businessId());
		result.put("businessName", business.label());
		result.put("expiresAt", row.expiresAt());
		result.put("role", SupportAccessRepository.SUPPORT_ROLE);
		return result;
	}

	/** Trạng thái phiên đang mở của chính người gọi cho một cơ sở. */
	public Map<String, Object> active(Jwt jwt, UUID businessId) {
		requireAccess(jwt);
		if (businessId == null) {
			throw ApiException.badRequest("BUSINESS_REQUIRED", "Vui lòng chọn cơ sở.");
		}
		OffsetDateTime now = OffsetDateTime.now(clock);
		var active = repository.findActive(userId(jwt), businessId, now);
		if (active.isEmpty()) {
			return Map.of("active", false);
		}
		GrantRow row = active.get();
		return Map.of("active", true, "grantId", row.id(), "expiresAt", row.expiresAt(), "reason", row.reason());
	}

	public void requireAccess(Jwt jwt) {
		if (!adminRepository.isPlatformAdmin(jwt)) {
			throw new ApiException(HttpStatus.FORBIDDEN, "PLATFORM_ADMIN_REQUIRED",
					"Chỉ nhân sự vận hành nền tảng mới được mở phiên hỗ trợ.");
		}
	}

	private GrantView view(GrantRow row, Map<UUID, String> businessNames, OffsetDateTime now) {
		String state;
		if (row.endedAt() != null) {
			state = "ENDED";
		}
		else if (row.expiresAt().isBefore(now)) {
			state = "EXPIRED";
		}
		else {
			state = "ACTIVE";
		}
		return new GrantView(row.id(), row.adminUserId(), row.businessId(),
				businessNames.getOrDefault(row.businessId(), "—"), row.ticketId(), row.reason(), row.grantedAt(),
				row.expiresAt(), row.endedAt(), state);
	}

	private Map<UUID, String> businessNames() {
		Map<UUID, String> names = new HashMap<>();
		for (BusinessRow business : tenantRepository.findAllBusinesses()) {
			names.put(business.id(), business.label());
		}
		return names;
	}

	private static UUID userId(Jwt jwt) {
		return UUID.fromString(jwt.getSubject());
	}

	public record GrantView(UUID id, UUID adminUserId, UUID businessId, String businessName, UUID ticketId,
			String reason, OffsetDateTime grantedAt, OffsetDateTime expiresAt, OffsetDateTime endedAt, String state) {
	}

	public record GrantRequest(UUID businessId, String reason, Integer minutes, UUID ticketId) {
	}
}
