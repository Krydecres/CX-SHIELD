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
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Repository;

import com.cxshield.backend.config.SmokeTestMode;
import com.cxshield.backend.supabase.SupabaseAdminClient;
import com.cxshield.backend.supabase.SupabaseException;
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

	private static final ParameterizedTypeReference<List<PushRow>> ROWS = new ParameterizedTypeReference<>() {
	};

	private static final ParameterizedTypeReference<List<PreferenceRow>> PREFS = new ParameterizedTypeReference<>() {
	};

	private static final ParameterizedTypeReference<List<MemberRow>> MEMBERS = new ParameterizedTypeReference<>() {
	};

	private static final ParameterizedTypeReference<List<AlertRow>> ALERTS = new ParameterizedTypeReference<>() {
	};

	private static final String COLUMNS = "id,business_id,branch_id,user_id,category,priority,title,body,deep_link,"
			+ "source_type,source_id,read_at,pushed_at,push_error,created_at";

	private final SupabaseAdminClient supabase;

	private final boolean smokeMode;

	private final Map<UUID, PushRow> store = new ConcurrentHashMap<>();

	/** Xoá mềm trong chế độ smoke: dòng vẫn nằm trong store để giữ dedupe. */
	private final Set<UUID> deletedIds = ConcurrentHashMap.newKeySet();

	private Boolean available;

	public PushNotificationRepository() {
		this(null, true);
	}

	@Autowired
	public PushNotificationRepository(SupabaseAdminClient supabase,
			@Autowired(required = false) SmokeTestMode smokeTestMode) {
		this(supabase, smokeTestMode != null && smokeTestMode.isEnabled());
	}

	PushNotificationRepository(SupabaseAdminClient supabase, boolean smokeMode) {
		this.supabase = supabase;
		this.smokeMode = smokeMode || supabase == null || !supabase.isEnabled();
	}

	/** Bảng đã được tạo chưa. Gọi một lần rồi nhớ kết quả. */
	public boolean isAvailable() {
		if (smokeMode) {
			return true;
		}
		if (available == null) {
			try {
				supabase.select("push_notifications", Map.of("select", "id", "limit", "1"), ROWS);
				available = Boolean.TRUE;
			}
			catch (SupabaseException ex) {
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

	// ------------------------------------------------------------------ đọc

	/**
	 * Hộp thư của một người trong các cơ sở họ là thành viên. Gồm thông báo riêng
	 * của họ và thông báo phát chung (user_id NULL) của cùng cơ sở.
	 */
	public List<PushRow> findForUser(UUID userId, Collection<UUID> businessIds, boolean unreadOnly, int limit) {
		if (businessIds.isEmpty()) {
			return List.of();
		}
		if (smokeMode) {
			return store.values()
				.stream()
				.filter(row -> businessIds.contains(row.businessId()))
				.filter(row -> userId.equals(row.userId()) || row.userId() == null)
				.filter(row -> !deletedIds.contains(row.id()))
				.filter(row -> !unreadOnly || row.readAt() == null)
				.sorted(Comparator.comparing(PushRow::createdAt).reversed())
				.limit(limit)
				.toList();
		}
		List<PushRow> merged = new ArrayList<>();
		merged.addAll(query(userId, businessIds, unreadOnly, limit, "eq." + userId));
		merged.addAll(query(userId, businessIds, unreadOnly, limit, "is.null"));
		return merged.stream()
			.sorted(Comparator.comparing(PushRow::createdAt).reversed())
			.limit(limit)
			.toList();
	}

	private List<PushRow> query(UUID userId, Collection<UUID> businessIds, boolean unreadOnly, int limit,
			String userFilter) {
		Map<String, String> query = new LinkedHashMap<>();
		query.put("select", COLUMNS);
		query.put("business_id", "in.(" + join(businessIds) + ")");
		query.put("user_id", userFilter);
		query.put("deleted_at", "is.null");
		if (unreadOnly) {
			query.put("read_at", "is.null");
		}
		query.put("order", "created_at.desc");
		query.put("limit", String.valueOf(limit));
		return supabase.select("push_notifications", query, ROWS);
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
		return query(userId, businessIds, true, 500, "eq." + userId).size()
				+ query(userId, businessIds, true, 500, "is.null").size();
	}

	public Optional<PushRow> findById(UUID id) {
		if (smokeMode) {
			return deletedIds.contains(id) ? Optional.empty() : Optional.ofNullable(store.get(id));
		}
		return supabase
			.select("push_notifications",
					Map.of("select", COLUMNS, "id", "eq." + id, "deleted_at", "is.null"), ROWS)
			.stream()
			.findFirst();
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
		return supabase.select("push_notifications",
				Map.of("select", COLUMNS, "pushed_at", "is.null", "deleted_at", "is.null", "order", "created_at.asc",
						"limit", String.valueOf(limit)),
				ROWS);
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
		return supabase.insert("push_notifications", body, ROWS)
			.stream()
			.findFirst()
			.orElse(stored);
	}

	public void markRead(UUID id, OffsetDateTime at) {
		if (smokeMode) {
			PushRow row = store.get(id);
			if (row != null) {
				store.put(id, row.withReadAt(at));
			}
			return;
		}
		supabase.update("push_notifications", Map.of("id", "eq." + id), Map.of("read_at", at));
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
		for (PushRow row : query(userId, businessIds, true, 500, "eq." + userId)) {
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
		supabase.update("push_notifications", Map.of("id", "eq." + id), body);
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
		supabase.update("push_notifications", Map.of("id", "eq." + id), Map.of("deleted_at", at));
	}

	// ------------------------------------------------------- thành viên, tuỳ chọn

	/** Thành viên đang hoạt động của cơ sở, dùng khi phát chung. */
	public List<UUID> findActiveMemberIds(UUID businessId) {
		if (smokeMode) {
			return List.of();
		}
		try {
			return supabase
				.select("memberships", Map.of("select", "user_id", "business_id", "eq." + businessId, "status",
						"eq.ACTIVE", "deleted_at", "is.null"), MEMBERS)
				.stream()
				.map(MemberRow::userId)
				.filter(java.util.Objects::nonNull)
				.distinct()
				.toList();
		}
		catch (SupabaseException ex) {
			return List.of();
		}
	}

	/** Tuỳ chọn nhận thông báo của người dùng cho một loại thông báo. */
	public Optional<PreferenceRow> findPreference(UUID userId, String category) {
		if (smokeMode) {
			return Optional.empty();
		}
		try {
			return supabase
				.select("notification_preferences", Map.of("select",
						"push_enabled,quiet_from,quiet_to,min_priority", "user_id", "eq." + userId, "category",
						"eq." + category), PREFS)
				.stream()
				.findFirst();
		}
		catch (SupabaseException ex) {
			// Bảng tuỳ chọn chưa có: coi như nhận tất cả.
			return Optional.empty();
		}
	}

	/** Xoá sạch kho trong bộ nhớ — chỉ dùng cho test. */
	public void clear() {
		store.clear();
		deletedIds.clear();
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
		Map<String, String> query = new LinkedHashMap<>();
		query.put("select", "id");
		query.put("source_type", "eq." + sourceType);
		query.put("source_id", "eq." + sourceId);
		query.put("user_id", "eq." + userId);
		query.put("limit", "1");
		return !supabase.select("push_notifications", query, ROWS).isEmpty();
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
			Map<String, String> query = new LinkedHashMap<>();
			query.put("select", "feedback_id,business_id,branch_id,severity,content,table_code,created_at");
			query.put("feedback_id", "not.is.null");
			query.put("created_at", "gte." + since);
			query.put("order", "created_at.desc");
			query.put("limit", String.valueOf(limit));
			return supabase.select("notifications", query, ALERTS);
		}
		catch (SupabaseException ex) {
			return List.of();
		}
	}

	private static String join(Collection<UUID> ids) {
		return ids.stream().map(UUID::toString).reduce((a, b) -> a + "," + b).orElse("");
	}

	// ------------------------------------------------------------------ record

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record PushRow(UUID id, @JsonAlias("business_id") UUID businessId,
			@JsonAlias("branch_id") UUID branchId, @JsonAlias("user_id") UUID userId, String category,
			String priority, String title, String body, @JsonAlias("deep_link") String deepLink,
			@JsonAlias("source_type") String sourceType, @JsonAlias("source_id") UUID sourceId,
			@JsonAlias("read_at") OffsetDateTime readAt, @JsonAlias("pushed_at") OffsetDateTime pushedAt,
			@JsonAlias("push_error") String pushError, @JsonAlias("created_at") OffsetDateTime createdAt) {

		public PushRow withId(UUID newId) {
			return new PushRow(newId, businessId, branchId, userId, category, priority, title, body, deepLink,
					sourceType, sourceId, readAt, pushedAt, pushError, createdAt);
		}

		public PushRow withReadAt(OffsetDateTime at) {
			return new PushRow(id, businessId, branchId, userId, category, priority, title, body, deepLink,
					sourceType, sourceId, at, pushedAt, pushError, createdAt);
		}

		public PushRow withPushedAt(OffsetDateTime at, String error) {
			return new PushRow(id, businessId, branchId, userId, category, priority, title, body, deepLink,
					sourceType, sourceId, readAt, at, error, createdAt);
		}

		public boolean urgent() {
			return "URGENT".equalsIgnoreCase(priority);
		}
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record PreferenceRow(@JsonAlias("push_enabled") Boolean pushEnabled,
			@JsonAlias("quiet_from") String quietFrom, @JsonAlias("quiet_to") String quietTo,
			@JsonAlias("min_priority") Integer minPriority) {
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
