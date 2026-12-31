package com.cxshield.backend.push;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Repository;

import com.cxshield.backend.config.SmokeTestMode;
import com.cxshield.backend.db.DatabaseException;
import com.cxshield.backend.db.Db;
import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/**
 * E35.2 / X6-01 — kho hộp thư thông báo đẩy (bảng {@code push_notifications}).
 *
 * <p>
 * Bảng do migration {@code database/n6_e35_2_push_notifications.sql} tạo. Chưa chạy
 * migration thì {@link #isAvailable()} trả {@code false} và service báo lỗi rõ ràng
 * thay vì ghi dữ liệu sai.
 */
@Repository
public class PushNotificationRepository {

	private static final String SELECT_BASE = "select id, business_id, branch_id, user_id, category, priority, title, body, "
			+ "deep_link, source_type, source_id, read_at, pushed_at, push_error, created_at from push_notifications";

	private static final String SELECT_WITH_PIN = "select id, business_id, branch_id, user_id, category, priority, title, body, "
			+ "deep_link, source_type, source_id, read_at, pushed_at, push_error, created_at, pinned_at from push_notifications";

	private final Db db;

	private final boolean smokeMode;

	private final Map<UUID, PushRow> store = new ConcurrentHashMap<>();

	/** Xoá mềm trong chế độ smoke: dòng vẫn nằm trong store để giữ dedupe. */
	private final Set<UUID> deletedIds = ConcurrentHashMap.newKeySet();

	/** Lưu tùy chọn giờ yên tĩnh trong chế độ smoke/test (key = userId:category). */
	private final Map<String, PreferenceRow> preferenceStore = new ConcurrentHashMap<>();

	private Boolean available;

	private Boolean pinnedColumnAvailable;

	public PushNotificationRepository() {
		this(null, true);
	}

	@Autowired
	public PushNotificationRepository(Db db,
			@Autowired(required = false) SmokeTestMode smokeTestMode) {
		this(db, smokeTestMode != null && smokeTestMode.isEnabled());
	}

	PushNotificationRepository(Db db, boolean smokeMode) {
		this.db = db;
		this.smokeMode = smokeMode || db == null || !db.isEnabled();
	}

	/** Bảng đã được tạo chưa. Gọi một lần rồi nhớ kết quả. */
	public boolean isAvailable() {
		if (smokeMode) {
			return true;
		}
		if (available == null) {
			try {
				db.update(db.service(), "select id from push_notifications limit 1");
				available = Boolean.TRUE;
			}
			catch (DatabaseException ex) {
				if (ex.getStatus() == 404 || "42P01".equals(ex.getCode()) || "PGRST205".equals(ex.getCode())) {
					available = Boolean.FALSE;
				}
				else {
					throw ex;
				}
			}
		}
		return available;
	}

	private boolean hasPinnedColumn() {
		if (smokeMode) {
			return true;
		}
		if (pinnedColumnAvailable == null) {
			try {
				db.update(db.service(), "select pinned_at from push_notifications limit 1");
				pinnedColumnAvailable = Boolean.TRUE;
			}
			catch (DatabaseException ex) {
				if ("42703".equals(ex.getCode()) || ex.getStatus() == 400) {
					pinnedColumnAvailable = Boolean.FALSE;
				}
				else {
					throw ex;
				}
			}
		}
		return pinnedColumnAvailable;
	}

	private String selectClause() {
		return hasPinnedColumn() ? SELECT_WITH_PIN : SELECT_BASE;
	}

	// ------------------------------------------------------------------ đọc

	/**
	 * Hộp thư của một người trong các cơ sở họ là thành viên. Gồm thông báo riêng
	 * của họ và thông báo phát chung (user_id NULL) của cùng cơ sở.
	 */
	public List<PushRow> findForUser(UUID userId, Collection<UUID> businessIds, boolean unreadOnly, int limit) {
		return findForUser(userId, businessIds, unreadOnly, false, null, limit);
	}

	/**
	 * E35.3 (M6-03): Hộp thư hỗ trợ lọc theo trạng thái (chưa đọc / đã ghim) và loại thông báo (category),
	 * đồng thời đưa các mục đã ghim lên đầu danh sách.
	 */
	public List<PushRow> findForUser(UUID userId, Collection<UUID> businessIds, boolean unreadOnly, boolean pinnedOnly,
			String category, int limit) {
		if (businessIds.isEmpty()) {
			return List.of();
		}
		String normalizedCategory = category == null || category.isBlank() ? null : category.trim().toUpperCase(java.util.Locale.ROOT);
		Comparator<PushRow> inboxOrder = Comparator
			.comparing((PushRow r) -> r.pinnedAt() != null ? 0 : 1)
			.thenComparing(PushRow::pinnedAt, Comparator.nullsLast(Comparator.reverseOrder()))
			.thenComparing(PushRow::createdAt, Comparator.nullsLast(Comparator.reverseOrder()));

		if (smokeMode) {
			return store.values()
				.stream()
				.filter(row -> businessIds.contains(row.businessId()))
				.filter(row -> userId.equals(row.userId()) || row.userId() == null)
				.filter(row -> !deletedIds.contains(row.id()))
				.filter(row -> !unreadOnly || row.readAt() == null)
				.filter(row -> !pinnedOnly || row.pinnedAt() != null)
				.filter(row -> normalizedCategory == null || normalizedCategory.equalsIgnoreCase(row.category()))
				.sorted(inboxOrder)
				.limit(limit)
				.toList();
		}
		if (pinnedOnly && !hasPinnedColumn()) {
			return List.of();
		}
		List<PushRow> merged = new ArrayList<>();
		merged.addAll(queryFiltered(businessIds, unreadOnly, pinnedOnly, normalizedCategory, limit, "user_id = ?", userId));
		merged.addAll(queryFiltered(businessIds, unreadOnly, pinnedOnly, normalizedCategory, limit, "user_id is null"));
		return merged.stream()
			.sorted(inboxOrder)
			.limit(limit)
			.toList();
	}

	/** {@code userCondition} là một trong hai điều kiện cố định ở trên, không lấy từ đầu vào người dùng. */
	private List<PushRow> query(Collection<UUID> businessIds, boolean unreadOnly, int limit, String userCondition,
			Object... userArgs) {
		return queryFiltered(businessIds, unreadOnly, false, null, limit, userCondition, userArgs);
	}

	private List<PushRow> queryFiltered(Collection<UUID> businessIds, boolean unreadOnly, boolean pinnedOnly,
			String category, int limit, String userCondition, Object... userArgs) {
		List<Object> args = new ArrayList<>();
		args.add(businessIds);
		args.addAll(List.of(userArgs));
		StringBuilder sql = new StringBuilder(selectClause())
			.append(" where business_id = any(?::uuid[]) and ")
			.append(userCondition)
			.append(" and deleted_at is null");
		if (unreadOnly) {
			sql.append(" and read_at is null");
		}
		if (pinnedOnly && hasPinnedColumn()) {
			sql.append(" and pinned_at is not null");
		}
		if (category != null) {
			sql.append(" and upper(category) = ?");
			args.add(category);
		}
		sql.append(hasPinnedColumn()
				? " order by pinned_at desc nulls last, created_at desc limit ?"
				: " order by created_at desc limit ?");
		args.add(limit);
		return db.list(db.service(), PushRow.class, sql.toString(), args.toArray());
	}

	public int countPinned(UUID userId, Collection<UUID> businessIds) {
		if (businessIds.isEmpty()) {
			return 0;
		}
		if (smokeMode) {
			return (int) store.values()
				.stream()
				.filter(row -> businessIds.contains(row.businessId()))
				.filter(row -> userId.equals(row.userId()) || row.userId() == null)
				.filter(row -> !deletedIds.contains(row.id()))
				.filter(row -> row.pinnedAt() != null)
				.count();
		}
		if (!hasPinnedColumn()) {
			return 0;
		}
		return queryFiltered(businessIds, false, true, null, 500, "user_id = ?", userId).size()
				+ queryFiltered(businessIds, false, true, null, 500, "user_id is null").size();
	}

	public int countUnread(UUID userId, Collection<UUID> businessIds) {
		if (businessIds.isEmpty()) {
			return 0;
		}
		if (smokeMode) {
			return (int) store.values()
				.stream()
				.filter(row -> businessIds.contains(row.businessId()))
				.filter(row -> userId.equals(row.userId()) || row.userId() == null)
				.filter(row -> !deletedIds.contains(row.id()))
				.filter(row -> row.readAt() == null)
				.count();
		}
		return query(businessIds, true, 500, "user_id = ?", userId).size()
				+ query(businessIds, true, 500, "user_id is null").size();
	}

	public Optional<PushRow> findById(UUID id) {
		if (smokeMode) {
			return deletedIds.contains(id) ? Optional.empty() : Optional.ofNullable(store.get(id));
		}
		return db.one(db.service(), PushRow.class, selectClause() + " where id = ? and deleted_at is null", id);
	}

	/** Các dòng đã tạo nhưng chưa đẩy tới thiết bị. */
	public List<PushRow> findPendingPush(int limit) {
		if (smokeMode) {
			return store.values()
				.stream()
				.filter(row -> row.pushedAt() == null)
				.filter(row -> !deletedIds.contains(row.id()))
				.sorted(Comparator.comparing(PushRow::createdAt))
				.limit(limit)
				.toList();
		}
		return db.list(db.service(), PushRow.class,
				selectClause() + " where pushed_at is null and deleted_at is null order by created_at limit ?", limit);
	}

	// ------------------------------------------------------------------ ghi

	public PushRow insert(PushRow row) {
		PushRow stored = row.id() == null ? row.withId(UUID.randomUUID()) : row;
		if (smokeMode) {
			store.put(stored.id(), stored);
			return stored;
		}
		Map<String, Object> body = new LinkedHashMap<>();
		body.put("id", stored.id());
		body.put("business_id", stored.businessId());
		body.put("branch_id", stored.branchId());
		body.put("user_id", stored.userId());
		body.put("category", stored.category());
		body.put("priority", stored.priority());
		body.put("title", stored.title());
		body.put("body", stored.body());
		body.put("deep_link", stored.deepLink());
		body.put("source_type", stored.sourceType());
		body.put("source_id", stored.sourceId());
		body.put("created_at", stored.createdAt());
		return db.insertReturning(db.service(), PushRow.class, "push_notifications", body).orElse(stored);
	}

	public void markRead(UUID id, OffsetDateTime at) {
		if (smokeMode) {
			PushRow row = store.get(id);
			if (row != null) {
				store.put(id, row.withReadAt(at));
			}
			return;
		}
		Map<String, Object> body = new LinkedHashMap<>();
		body.put("read_at", at);
		db.updateColumns(db.service(), "push_notifications", body, "id = ?", id);
	}

	/** E35.3 (M6-03): Ghim (at != null) hoặc bỏ ghim (at == null) một thông báo trong hộp thư. */
	public void setPinned(UUID id, OffsetDateTime at) {
		if (smokeMode) {
			PushRow row = store.get(id);
			if (row != null) {
				store.put(id, row.withPinnedAt(at));
			}
			return;
		}
		if (!hasPinnedColumn()) {
			throw new com.cxshield.backend.common.ApiException(
					org.springframework.http.HttpStatus.SERVICE_UNAVAILABLE,
					"E353_MIGRATION_REQUIRED",
					"Chưa chạy database/n6_e35_3_inbox_quiet_hours.sql nên chưa hỗ trợ ghim thông báo.");
		}
		Map<String, Object> body = new LinkedHashMap<>();
		body.put("pinned_at", at);
		db.updateColumns(db.service(), "push_notifications", body, "id = ?", id);
	}

	public int markAllRead(UUID userId, Collection<UUID> businessIds, OffsetDateTime at) {
		if (businessIds.isEmpty()) {
			return 0;
		}
		if (smokeMode) {
			int changed = 0;
			for (PushRow row : new ArrayList<>(store.values())) {
				boolean mine = userId.equals(row.userId()) && businessIds.contains(row.businessId());
				if (mine && row.readAt() == null) {
					store.put(row.id(), row.withReadAt(at));
					changed++;
				}
			}
			return changed;
		}
		int changed = 0;
		for (PushRow row : query(businessIds, true, 500, "user_id = ?", userId)) {
			markRead(row.id(), at);
			changed++;
		}
		return changed;
	}

	public void markPushed(UUID id, OffsetDateTime at, String error) {
		if (smokeMode) {
			PushRow row = store.get(id);
			if (row != null) {
				store.put(id, row.withPushedAt(at, error));
			}
			return;
		}
		Map<String, Object> body = new LinkedHashMap<>();
		body.put("pushed_at", at);
		body.put("push_error", error);
		db.updateColumns(db.service(), "push_notifications", body, "id = ?", id);
	}

	/**
	 * Xoá mềm một thông báo khỏi hộp thư của người dùng. Dòng vẫn được giữ lại
	 * để unique index chặn mirror tạo lại cùng một cảnh báo.
	 */
	public void softDelete(UUID id, OffsetDateTime at) {
		if (smokeMode) {
			deletedIds.add(id);
			return;
		}
		db.updateColumns(db.service(), "push_notifications", Map.of("deleted_at", at), "id = ?", id);
	}

	// ------------------------------------------------------- thành viên, tuỳ chọn

	/** Thành viên đang hoạt động của cơ sở, dùng khi phát chung. */
	public List<UUID> findActiveMemberIds(UUID businessId) {
		if (smokeMode) {
			return List.of();
		}
		try {
			return db.list(db.service(), MemberRow.class, """
					select user_id from memberships
					where business_id = ? and status = 'ACTIVE' and deleted_at is null
					""", businessId)
				.stream()
				.map(MemberRow::userId)
				.filter(java.util.Objects::nonNull)
				.distinct()
				.toList();
		}
		catch (DatabaseException ex) {
			return List.of();
		}
	}

	/**
	 * SCRUM-616: người dùng có phải thành viên ACTIVE của cơ sở không. Tra bằng
	 * service session trên bảng {@code memberships} (cùng cách {@link #findActiveMemberIds})
	 * nên không phụ thuộc token/RLS của người gọi. Chế độ smoke không có dữ liệu
	 * membership nên trả {@code false} (fail-closed) thay vì cho qua mù quáng.
	 */
	public boolean isActiveMember(UUID businessId, UUID userId) {
		if (businessId == null || userId == null || smokeMode) {
			return false;
		}
		try {
			return !db.list(db.service(), MemberRow.class, """
					select user_id from memberships
					where business_id = ? and user_id = ? and status = 'ACTIVE' and deleted_at is null
					limit 1
					""", businessId, userId)
				.isEmpty();
		}
		catch (DatabaseException ex) {
			return false;
		}
	}

	/** Tuỳ chọn nhận thông báo của người dùng cho một loại thông báo. */
	public Optional<PreferenceRow> findPreference(UUID userId, String category) {
		String normCategory = category == null ? "" : category.trim().toUpperCase(java.util.Locale.ROOT);
		if (smokeMode) {
			return Optional.ofNullable(preferenceStore.get(userId + ":" + normCategory));
		}
		try {
			return db.one(db.service(), PreferenceRow.class, """
					select category, push_enabled, quiet_from::text as quiet_from, quiet_to::text as quiet_to, min_priority
					from notification_preferences
					where user_id = ? and upper(category) = ?
					""", userId, normCategory);
		}
		catch (DatabaseException ex) {
			// Bảng tuỳ chọn chưa có: coi như nhận tất cả.
			return Optional.empty();
		}
	}

	/** E35.3 (M6-03): Toàn bộ tuỳ chọn thông báo & giờ yên tĩnh của người dùng. */
	public List<PreferenceRow> findAllPreferences(UUID userId) {
		if (smokeMode) {
			String prefix = userId + ":";
			return preferenceStore.entrySet()
				.stream()
				.filter(e -> e.getKey().startsWith(prefix))
				.map(Map.Entry::getValue)
				.toList();
		}
		try {
			return db.list(db.service(), PreferenceRow.class, """
					select category, push_enabled, quiet_from::text as quiet_from, quiet_to::text as quiet_to, min_priority
					from notification_preferences
					where user_id = ?
					order by category
					""", userId);
		}
		catch (DatabaseException ex) {
			return List.of();
		}
	}

	/** E35.3 (M6-03): Lưu (upsert) tuỳ chọn nhận thông báo & giờ yên tĩnh theo loại. */
	public PreferenceRow upsertPreference(UUID userId, String category, boolean pushEnabled, String quietFrom,
			String quietTo, int minPriority) {
		String normCategory = category.trim().toUpperCase(java.util.Locale.ROOT);
		PreferenceRow saved = new PreferenceRow(normCategory, pushEnabled, quietFrom, quietTo, minPriority);
		if (smokeMode) {
			preferenceStore.put(userId + ":" + normCategory, saved);
			return saved;
		}
		db.update(db.service(), """
				insert into notification_preferences (user_id, category, push_enabled, quiet_from, quiet_to, min_priority)
				values (?, ?, ?, cast(? as time), cast(? as time), ?)
				on conflict (user_id, category) do update
				set push_enabled = excluded.push_enabled,
				    quiet_from = excluded.quiet_from,
				    quiet_to = excluded.quiet_to,
				    min_priority = excluded.min_priority
				""", userId, normCategory, pushEnabled, quietFrom, quietTo, minPriority);
		return saved;
	}

	/** Xoá sạch kho trong bộ nhớ — chỉ dùng cho test. */
	public void clear() {
		store.clear();
		deletedIds.clear();
		preferenceStore.clear();
	}

	/**
	 * Đã có thông báo cho nguồn này của người dùng chưa — dùng khi đồng bộ từ
	 * nhật ký cảnh báo để không tạo trùng.
	 */
	public boolean existsBySource(String sourceType, UUID sourceId, UUID userId) {
		if (smokeMode) {
			return store.values()
				.stream()
				.anyMatch(row -> sourceType.equals(row.sourceType()) && sourceId.equals(row.sourceId())
						&& java.util.Objects.equals(userId, row.userId()));
		}
		return !db.list(db.service(), PushRow.class, """
				select id from push_notifications
				where source_type = ? and source_id = ? and user_id = ?
				limit 1
				""", sourceType, sourceId, userId).isEmpty();
	}

	/**
	 * Đọc nhật ký cảnh báo của N4 để đồng bộ sang hộp thư đẩy.
	 *
	 * <p>
	 * Chỉ **đọc** bảng {@code notifications} của Người 4, không ghi vào đó: bảng ấy
	 * là nhật ký gửi theo kênh, mỗi sự cố có thể sinh nhiều dòng (Telegram + Zalo +
	 * Email), nên ở đây gom theo {@code feedback_id}.
	 */
	public List<AlertRow> findRecentAlerts(OffsetDateTime since, int limit) {
		if (smokeMode) {
			return List.of();
		}
		try {
			return db.list(db.service(), AlertRow.class, """
					select feedback_id, business_id, branch_id, severity, content, table_code, created_at
					from notifications
					where feedback_id is not null and created_at >= ?
					order by created_at desc
					limit ?
					""", since, limit);
		}
		catch (DatabaseException ex) {
			return List.of();
		}
	}


	// ------------------------------------------------------------------ record

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record PushRow(UUID id, @JsonAlias("business_id") UUID businessId,
			@JsonAlias("branch_id") UUID branchId, @JsonAlias("user_id") UUID userId, String category,
			String priority, String title, String body, @JsonAlias("deep_link") String deepLink,
			@JsonAlias("source_type") String sourceType, @JsonAlias("source_id") UUID sourceId,
			@JsonAlias("read_at") OffsetDateTime readAt, @JsonAlias("pushed_at") OffsetDateTime pushedAt,
			@JsonAlias("push_error") String pushError, @JsonAlias("created_at") OffsetDateTime createdAt,
			@JsonAlias("pinned_at") OffsetDateTime pinnedAt) {

		public PushRow(UUID id, UUID businessId, UUID branchId, UUID userId, String category, String priority,
				String title, String body, String deepLink, String sourceType, UUID sourceId, OffsetDateTime readAt,
				OffsetDateTime pushedAt, String pushError, OffsetDateTime createdAt) {
			this(id, businessId, branchId, userId, category, priority, title, body, deepLink, sourceType, sourceId,
					readAt, pushedAt, pushError, createdAt, null);
		}

		public PushRow withId(UUID newId) {
			return new PushRow(newId, businessId, branchId, userId, category, priority, title, body, deepLink,
					sourceType, sourceId, readAt, pushedAt, pushError, createdAt, pinnedAt);
		}

		public PushRow withReadAt(OffsetDateTime at) {
			return new PushRow(id, businessId, branchId, userId, category, priority, title, body, deepLink,
					sourceType, sourceId, at, pushedAt, pushError, createdAt, pinnedAt);
		}

		public PushRow withPushedAt(OffsetDateTime at, String error) {
			return new PushRow(id, businessId, branchId, userId, category, priority, title, body, deepLink,
					sourceType, sourceId, readAt, at, error, createdAt, pinnedAt);
		}

		public PushRow withPinnedAt(OffsetDateTime at) {
			return new PushRow(id, businessId, branchId, userId, category, priority, title, body, deepLink,
					sourceType, sourceId, readAt, pushedAt, pushError, createdAt, at);
		}

		public boolean urgent() {
			return "URGENT".equalsIgnoreCase(priority);
		}
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record PreferenceRow(String category, @JsonAlias("push_enabled") Boolean pushEnabled,
			@JsonAlias("quiet_from") String quietFrom, @JsonAlias("quiet_to") String quietTo,
			@JsonAlias("min_priority") Integer minPriority) {

		public PreferenceRow(Boolean pushEnabled, String quietFrom, String quietTo, Integer minPriority) {
			this(null, pushEnabled, quietFrom, quietTo, minPriority);
		}
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record MemberRow(@JsonAlias("user_id") UUID userId) {
	}

	/** Một dòng nhật ký cảnh báo (N4) đọc sang để đồng bộ. */
	@JsonIgnoreProperties(ignoreUnknown = true)
	public record AlertRow(@JsonAlias("feedback_id") UUID feedbackId, @JsonAlias("business_id") UUID businessId,
			@JsonAlias("branch_id") UUID branchId, Integer severity, String content,
			@JsonAlias("table_code") String tableCode, @JsonAlias("created_at") OffsetDateTime createdAt) {
	}
}
