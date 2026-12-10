package com.cxshield.backend.platform;

import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Repository;

import com.cxshield.backend.config.SmokeTestMode;
import com.cxshield.backend.supabase.SupabaseAdminClient;
import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/**
 * D6-12 / E36.3 — phiên truy cập hỗ trợ có kiểm soát (bảng support_access_grants).
 *
 * <p>
 * Mỗi phiên gắn với một nhân sự vận hành, một cơ sở, một lý do và một thời điểm
 * hết hạn; kết thúc sớm thì ghi {@code ended_at}. Bảng chỉ mở cho service role.
 */
@Repository
public class SupportAccessRepository {

	/**
	 * Vai trò tổng hợp cấp cho nhân sự vận hành khi đang có phiên hỗ trợ. Không phải
	 * OWNER/BRANCH_MANAGER nên mọi thao tác ghi vẫn bị chặn như trước.
	 */
	public static final String SUPPORT_ROLE = "SUPPORT";

	private static final ParameterizedTypeReference<List<GrantRow>> GRANTS = new ParameterizedTypeReference<>() {
	};

	private static final String GRANT_COLUMNS = "id,admin_user_id,business_id,ticket_id,reason,granted_at,expires_at,ended_at";

	private final SupabaseAdminClient supabase;

	private final boolean smokeMode;

	private final Map<UUID, GrantRow> store = new LinkedHashMap<>();

	public SupportAccessRepository() {
		this(null, true);
	}

	@Autowired
	public SupportAccessRepository(SupabaseAdminClient supabase,
			@Autowired(required = false) SmokeTestMode smokeTestMode) {
		this(supabase, smokeTestMode != null && smokeTestMode.isEnabled());
	}

	SupportAccessRepository(SupabaseAdminClient supabase, boolean smokeMode) {
		this.supabase = supabase;
		this.smokeMode = smokeMode || supabase == null || !supabase.isEnabled();
	}

	public List<GrantRow> findRecent(int limit) {
		if (smokeMode) {
			return store.values()
				.stream()
				.sorted((a, b) -> b.grantedAt().compareTo(a.grantedAt()))
				.limit(limit)
				.toList();
		}
		return supabase.select("support_access_grants",
				Map.of("select", GRANT_COLUMNS, "order", "granted_at.desc", "limit", String.valueOf(limit)), GRANTS);
	}

	public Optional<GrantRow> findById(UUID id) {
		if (smokeMode) {
			return Optional.ofNullable(store.get(id));
		}
		return supabase.select("support_access_grants", Map.of("select", GRANT_COLUMNS, "id", "eq." + id), GRANTS)
			.stream()
			.findFirst();
	}

	/** Phiên còn hiệu lực: chưa kết thúc và chưa quá hạn. */
	public Optional<GrantRow> findActive(UUID adminUserId, UUID businessId, OffsetDateTime now) {
		if (smokeMode) {
			return store.values()
				.stream()
				.filter(row -> adminUserId.equals(row.adminUserId()))
				.filter(row -> businessId.equals(row.businessId()))
				.filter(row -> row.endedAt() == null)
				.filter(row -> row.expiresAt().isAfter(now))
				.findFirst();
		}
		return supabase
			.select("support_access_grants", Map.of("select", GRANT_COLUMNS, "admin_user_id", "eq." + adminUserId,
					"business_id", "eq." + businessId, "ended_at", "is.null", "expires_at", "gt." + now,
					"order", "granted_at.desc", "limit", "1"), GRANTS)
			.stream()
			.findFirst();
	}

	/** Mọi phiên còn hiệu lực của một nhân sự vận hành (dùng để cấp quyền đọc cơ sở). */
	public List<GrantRow> findActiveByAdmin(UUID adminUserId, OffsetDateTime now) {
		if (smokeMode) {
			return store.values()
				.stream()
				.filter(row -> adminUserId.equals(row.adminUserId()))
				.filter(row -> row.endedAt() == null)
				.filter(row -> row.expiresAt().isAfter(now))
				.toList();
		}
		return supabase.select("support_access_grants",
				Map.of("select", GRANT_COLUMNS, "admin_user_id", "eq." + adminUserId, "ended_at", "is.null",
						"expires_at", "gt." + now, "order", "granted_at.desc"),
				GRANTS);
	}

	public GrantRow insert(GrantRow row) {
		if (smokeMode) {
			store.put(row.id(), row);
			return row;
		}
		Map<String, Object> body = new LinkedHashMap<>();
		body.put("id", row.id());
		body.put("admin_user_id", row.adminUserId());
		body.put("business_id", row.businessId());
		body.put("ticket_id", row.ticketId());
		body.put("reason", row.reason());
		body.put("granted_at", row.grantedAt().toString());
		body.put("expires_at", row.expiresAt().toString());
		return supabase.insert("support_access_grants", body, GRANTS).getFirst();
	}

	public void end(UUID id, OffsetDateTime now) {
		if (smokeMode) {
			GrantRow old = store.get(id);
			if (old != null) {
				store.put(id, new GrantRow(old.id(), old.adminUserId(), old.businessId(), old.ticketId(),
						old.reason(), old.grantedAt(), old.expiresAt(), now));
			}
			return;
		}
		supabase.update("support_access_grants", Map.of("id", "eq." + id), Map.of("ended_at", now.toString()));
	}

	/** Chỉ dùng cho test/smoke: nạp sẵn dữ liệu. */
	void seed(GrantRow row) {
		store.put(row.id(), row);
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record GrantRow(UUID id, @JsonAlias("admin_user_id") UUID adminUserId,
			@JsonAlias("business_id") UUID businessId, @JsonAlias("ticket_id") UUID ticketId, String reason,
			@JsonAlias("granted_at") OffsetDateTime grantedAt, @JsonAlias("expires_at") OffsetDateTime expiresAt,
			@JsonAlias("ended_at") OffsetDateTime endedAt) {
	}
}
