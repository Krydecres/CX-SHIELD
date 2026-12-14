package com.cxshield.backend.platform;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Comparator;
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
 * D6-12 / E36.3 — cờ tính năng và ghi đè theo gói/cơ sở.
 *
 * <p>
 * Bảng chỉ mở cho service role (RLS không có policy), nên mọi truy vấn ở đây dùng
 * quyền quản trị và chỉ được gọi sau khi đã xác nhận PLATFORM_ADMIN.
 */
@Repository
public class FeatureFlagRepository {

	private static final String FLAG_SELECT = "select id, key, description, default_on, created_at, updated_at "
			+ "from feature_flags";

	private static final String OVERRIDE_SELECT = "select id, flag_id, plan_id, business_id, enabled, reason, created_by, "
			+ "created_at from feature_flag_overrides";

	private final Db db;

	private final boolean smokeMode;

	private final Map<UUID, FlagRow> flagStore = new LinkedHashMap<>();

	private final Map<UUID, OverrideRow> overrideStore = new LinkedHashMap<>();

	public FeatureFlagRepository() {
		this(null, true);
	}

	@Autowired
	public FeatureFlagRepository(Db db,
			@Autowired(required = false) SmokeTestMode smokeTestMode) {
		this(db, smokeTestMode != null && smokeTestMode.isEnabled());
	}

	FeatureFlagRepository(Db db, boolean smokeMode) {
		this.db = db;
		this.smokeMode = smokeMode || db == null || !db.isEnabled();
	}

	public List<FlagRow> findAll() {
		if (smokeMode) {
			return flagStore.values().stream().sorted(Comparator.comparing(FlagRow::key)).toList();
		}
		return db.list(db.service(), FlagRow.class, FLAG_SELECT + " order by key");
	}

	public Optional<FlagRow> findById(UUID id) {
		if (smokeMode) {
			return Optional.ofNullable(flagStore.get(id));
		}
		return db.one(db.service(), FlagRow.class, FLAG_SELECT + " where id = ?", id);
	}

	public Optional<FlagRow> findByKey(String key) {
		if (smokeMode) {
			return flagStore.values().stream().filter(flag -> flag.key().equals(key)).findFirst();
		}
		return db.one(db.service(), FlagRow.class, FLAG_SELECT + " where key = ?", key);
	}

	public FlagRow insert(FlagRow row) {
		if (smokeMode) {
			flagStore.put(row.id(), row);
			return row;
		}
		Map<String, Object> body = new LinkedHashMap<>();
		body.put("id", row.id());
		body.put("key", row.key());
		body.put("description", row.description());
		body.put("default_on", row.defaultOn());
		return db.insertReturning(db.service(), FlagRow.class, "feature_flags", body).orElseThrow();
	}

	public void update(UUID id, Map<String, Object> values) {
		if (smokeMode) {
			FlagRow old = flagStore.get(id);
			if (old == null) {
				return;
			}
			flagStore.put(id, new FlagRow(old.id(), old.key(), old.description(),
					values.containsKey("default_on") ? (Boolean) values.get("default_on") : old.defaultOn(),
					old.createdAt(), old.updatedAt()));
			return;
		}
		db.updateColumns(db.service(), "feature_flags", values, "id = ?", id);
	}

	public List<OverrideRow> findOverrides() {
		if (smokeMode) {
			return List.copyOf(overrideStore.values());
		}
		return db.list(db.service(), OverrideRow.class, OVERRIDE_SELECT + " order by created_at desc");
	}

	public Optional<OverrideRow> findOverride(UUID flagId, UUID businessId, UUID planId) {
		if (smokeMode) {
			return overrideStore.values()
				.stream()
				.filter(row -> flagId.equals(row.flagId()))
				.filter(row -> businessId != null && businessId.equals(row.businessId())
						|| planId != null && planId.equals(row.planId()))
				.findFirst();
		}
		if (businessId != null) {
			return db.one(db.service(), OverrideRow.class, OVERRIDE_SELECT + " where flag_id = ? and business_id = ?",
					flagId, businessId);
		}
		return db.one(db.service(), OverrideRow.class, OVERRIDE_SELECT + " where flag_id = ? and plan_id = ?", flagId,
				planId);
	}

	public OverrideRow insertOverride(OverrideRow row) {
		if (smokeMode) {
			overrideStore.put(row.id(), row);
			return row;
		}
		Map<String, Object> body = new LinkedHashMap<>();
		body.put("id", row.id());
		body.put("flag_id", row.flagId());
		body.put("plan_id", row.planId());
		body.put("business_id", row.businessId());
		body.put("enabled", row.enabled());
		body.put("reason", row.reason());
		body.put("created_by", row.createdBy());
		return db.insertReturning(db.service(), OverrideRow.class, "feature_flag_overrides", body).orElseThrow();
	}

	public void updateOverride(UUID id, Map<String, Object> values) {
		if (smokeMode) {
			OverrideRow old = overrideStore.get(id);
			if (old == null) {
				return;
			}
			overrideStore.put(id, new OverrideRow(old.id(), old.flagId(), old.planId(), old.businessId(),
					values.containsKey("enabled") ? (Boolean) values.get("enabled") : old.enabled(),
					values.containsKey("reason") ? (String) values.get("reason") : old.reason(), old.createdBy(),
					old.createdAt()));
			return;
		}
		db.updateColumns(db.service(), "feature_flag_overrides", values, "id = ?", id);
	}

	public Optional<OverrideRow> findOverrideById(UUID id) {
		if (smokeMode) {
			return Optional.ofNullable(overrideStore.get(id));
		}
		return db.one(db.service(), OverrideRow.class, OVERRIDE_SELECT + " where id = ?", id);
	}

	public void deleteOverride(UUID id) {
		if (smokeMode) {
			overrideStore.remove(id);
			return;
		}
		db.update(db.service(), "delete from feature_flag_overrides where id = ?", id);
	}

	/** Chỉ dùng cho test/smoke: nạp sẵn dữ liệu. */
	void seed(FlagRow flag, List<OverrideRow> overrides) {
		flagStore.put(flag.id(), flag);
		for (OverrideRow override : overrides == null ? List.<OverrideRow>of() : overrides) {
			overrideStore.put(override.id(), override);
		}
	}

	public List<OverrideRow> overridesOf(UUID flagId) {
		if (smokeMode) {
			List<OverrideRow> rows = new ArrayList<>();
			for (OverrideRow row : overrideStore.values()) {
				if (flagId.equals(row.flagId())) {
					rows.add(row);
				}
			}
			return rows;
		}
		return db.list(db.service(), OverrideRow.class, OVERRIDE_SELECT + " where flag_id = ?", flagId);
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record FlagRow(UUID id, String key, String description, @JsonAlias("default_on") Boolean defaultOn,
			@JsonAlias("created_at") OffsetDateTime createdAt, @JsonAlias("updated_at") OffsetDateTime updatedAt) {

		public boolean isDefaultOn() {
			return Boolean.TRUE.equals(defaultOn);
		}
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record OverrideRow(UUID id, @JsonAlias("flag_id") UUID flagId, @JsonAlias("plan_id") UUID planId,
			@JsonAlias("business_id") UUID businessId, Boolean enabled, String reason,
			@JsonAlias("created_by") UUID createdBy, @JsonAlias("created_at") OffsetDateTime createdAt) {

		public boolean isEnabled() {
			return Boolean.TRUE.equals(enabled);
		}
	}
}
