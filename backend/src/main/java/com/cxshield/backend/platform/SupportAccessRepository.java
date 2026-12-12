package com.cxshield.backend.platform;

import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Repository;

import com.cxshield.backend.config.SmokeTestMode;
import com.cxshield.backend.db.Db;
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

	private static final String GRANT_SELECT = "select id, admin_user_id, business_id, ticket_id, reason, granted_at, "
			+ "expires_at, ended_at from support_access_grants";

	private final Db db;

	private final boolean smokeMode;

	private final Map<UUID, GrantRow> store = new LinkedHashMap<>();

	public SupportAccessRepository() {
		this(null, true);
	}

	@Autowired
	public SupportAccessRepository(Db db,
			@Autowired(required = false) SmokeTestMode smokeTestMode) {
		this(db, smokeTestMode != null && smokeTestMode.isEnabled());
	}

	SupportAccessRepository(Db db, boolean smokeMode) {
		this.db = db;
		this.smokeMode = smokeMode || db == null || !db.isEnabled();
	}

	public List<GrantRow> findRecent(int limit) {
		if (smokeMode) {
			return store.values()
				.stream()
				.sorted((a, b) -> b.grantedAt().compareTo(a.grantedAt()))
				.limit(limit)
				.toList();
		}
		return db.list(db.service(), GrantRow.class, GRANT_SELECT + " order by granted_at desc limit ?", limit);
	}

	public Optional<GrantRow> findById(UUID id) {
		if (smokeMode) {
			return Optional.ofNullable(store.get(id));
		}
		return db.one(db.service(), GrantRow.class, GRANT_SELECT + " where id = ?", id);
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
		return db.one(db.service(), GrantRow.class, GRANT_SELECT
				+ " where admin_user_id = ? and business_id = ? and ended_at is null and expires_at > ?"
				+ " order by granted_at desc limit 1", adminUserId, businessId, now);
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
		return db.list(db.service(), GrantRow.class, GRANT_SELECT
				+ " where admin_user_id = ? and ended_at is null and expires_at > ? order by granted_at desc", adminUserId,
				now);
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
		return db.insertReturning(db.service(), GrantRow.class, "support_access_grants", body).orElseThrow();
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
		db.update(db.service(), "update support_access_grants set ended_at = ? where id = ?", now, id);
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
