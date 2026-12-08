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
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Repository;

import com.cxshield.backend.config.SmokeTestMode;
import com.cxshield.backend.supabase.SupabaseAdminClient;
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

	private static final ParameterizedTypeReference<List<FlagRow>> FLAGS = new ParameterizedTypeReference<>() {
	};

	private static final ParameterizedTypeReference<List<OverrideRow>> OVERRIDES = new ParameterizedTypeReference<>() {
	};

	private static final String FLAG_COLUMNS = "id,key,description,default_on,created_at,updated_at";

	private static final String OVERRIDE_COLUMNS = "id,flag_id,plan_id,business_id,enabled,reason,created_by,created_at";

	private final SupabaseAdminClient supabase;

	private final boolean smokeMode;

	private final Map<UUID, FlagRow> flagStore = new LinkedHashMap<>();

	private final Map<UUID, OverrideRow> overrideStore = new LinkedHashMap<>();

	public FeatureFlagRepository() {
		this(null, true);
	}

	@Autowired
	public FeatureFlagRepository(SupabaseAdminClient supabase,
			@Autowired(required = false) SmokeTestMode smokeTestMode) {
		this(supabase, smokeTestMode != null && smokeTestMode.isEnabled());
	}

	FeatureFlagRepository(SupabaseAdminClient supabase, boolean smokeMode) {
		this.supabase = supabase;
		this.smokeMode = smokeMode || supabase == null || !supabase.isEnabled();
	}

	public List<FlagRow> findAll() {
		if (smokeMode) {
			return flagStore.values().stream().sorted(Comparator.comparing(FlagRow::key)).toList();
		}
		return supabase.select("feature_flags", Map.of("select", FLAG_COLUMNS, "order", "key.asc"), FLAGS);
	}

	public Optional<FlagRow> findById(UUID id) {
		if (smokeMode) {
			return Optional.ofNullable(flagStore.get(id));
		}
		return supabase.select("feature_flags", Map.of("select", FLAG_COLUMNS, "id", "eq." + id), FLAGS)
			.stream()
			.findFirst();
	}

	public Optional<FlagRow> findByKey(String key) {
		if (smokeMode) {
			return flagStore.values().stream().filter(flag -> flag.key().equals(key)).findFirst();
		}
		return supabase.select("feature_flags", Map.of("select", FLAG_COLUMNS, "key", "eq." + key), FLAGS)
			.stream()
			.findFirst();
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
		return supabase.insert("feature_flags", body, FLAGS).getFirst();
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
		supabase.update("feature_flags", Map.of("id", "eq." + id), values);
	}

	public List<OverrideRow> findOverrides() {
		if (smokeMode) {
			return List.copyOf(overrideStore.values());
		}
		return supabase.select("feature_flag_overrides", Map.of("select", OVERRIDE_COLUMNS, "order", "created_at.desc"),
				OVERRIDES);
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
		Map<String, String> query = new LinkedHashMap<>();
		query.put("select", OVERRIDE_COLUMNS);
		query.put("flag_id", "eq." + flagId);
		if (businessId != null) {
			query.put("business_id", "eq." + businessId);
		}
		else {
			query.put("plan_id", "eq." + planId);
		}
		return supabase.select("feature_flag_overrides", query, OVERRIDES).stream().findFirst();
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
		return supabase.insert("feature_flag_overrides", body, OVERRIDES).getFirst();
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
		supabase.update("feature_flag_overrides", Map.of("id", "eq." + id), values);
	}

	public Optional<OverrideRow> findOverrideById(UUID id) {
		if (smokeMode) {
			return Optional.ofNullable(overrideStore.get(id));
		}
		return supabase
			.select("feature_flag_overrides", Map.of("select", OVERRIDE_COLUMNS, "id", "eq." + id), OVERRIDES)
			.stream()
			.findFirst();
	}

	public void deleteOverride(UUID id) {
		if (smokeMode) {
			overrideStore.remove(id);
			return;
		}
		supabase.delete("feature_flag_overrides", Map.of("id", "eq." + id));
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
		return supabase.select("feature_flag_overrides",
				Map.of("select", OVERRIDE_COLUMNS, "flag_id", "eq." + flagId), OVERRIDES);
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
