package com.cxshield.backend.onboarding;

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

/** Kho checklist thiết lập ban đầu (SCRUM-470 / E33.2). */
@Repository
public class OnboardingChecklistRepository {

	private static final ParameterizedTypeReference<List<ChecklistStepRow>> ROWS = new ParameterizedTypeReference<>() {
	};

	private static final List<String> DEFAULT_STEPS = List.of("place", "qr", "alert", "print", "brand", "branch",
			"staff", "funnel", "review");

	private final SupabaseAdminClient supabase;
	private final boolean smokeMode;
	private final Map<UUID, ChecklistStepRow> store = new ConcurrentHashMap<>();

	public OnboardingChecklistRepository() {
		this(null, true);
	}

	@Autowired
	public OnboardingChecklistRepository(SupabaseAdminClient supabase,
			@Autowired(required = false) SmokeTestMode smokeTestMode) {
		this(supabase, smokeTestMode != null && smokeTestMode.isEnabled());
	}

	OnboardingChecklistRepository(SupabaseAdminClient supabase, boolean smokeMode) {
		this.supabase = supabase;
		this.smokeMode = smokeMode || supabase == null || !supabase.isEnabled();
	}

	/**
	 * Jira/E33.2 dùng tên onboarding_checklist_items. Trước khi migration được
	 * apply thì vẫn fallback sang tên cũ để app không gãy.
	 */
	private String table() {
		if (smokeMode) {
			return "onboarding_checklist_items";
		}
		try {
			supabase.select("onboarding_checklist_items", Map.of("select", "id", "limit", "1"),
					new ParameterizedTypeReference<List<Map<String, Object>>>() {});
			return "onboarding_checklist_items";
		}
		catch (Exception e) {
			return "onboarding_checklists";
		}
	}

	public List<ChecklistStepRow> findByBusiness(UUID businessId) {
		if (smokeMode) {
			return store.values()
				.stream()
				.filter(r -> businessId.equals(r.businessId()))
				.sorted(Comparator.comparingInt(ChecklistStepRow::position))
				.toList();
		}
		return supabase.select(table(),
				Map.of("select", "*", "business_id", "eq." + businessId, "order", "position.asc"), ROWS);
	}

	public ChecklistStepRow insert(ChecklistStepRow row) {
		if (smokeMode) {
			store.put(row.id(), row);
			return row;
		}
		Map<String, Object> body = new LinkedHashMap<>();
		body.put("id", row.id());
		body.put("business_id", row.businessId());
		body.put("step_code", row.stepCode());
		body.put("title", row.title());
		body.put("description", row.description());
		body.put("screen_code", row.screenCode());
		body.put("target_path", row.targetPath());
		body.put("target_label", row.targetLabel());
		body.put("position", row.position());
		body.put("required", row.required());
		try {
			return supabase.insert(table(), body, ROWS).getFirst();
		}
		catch (com.cxshield.backend.supabase.SupabaseException ex) {
			// Chưa chạy migration target_path/target_label: vẫn tạo được bước.
			if (!"42703".equals(ex.getCode())) {
				throw ex;
			}
			body.remove("target_path");
			body.remove("target_label");
			return supabase.insert(table(), body, ROWS).getFirst();
		}
	}

	public Optional<ChecklistStepRow> findById(UUID id) {
		if (smokeMode) {
			return Optional.ofNullable(store.get(id));
		}
		return supabase.select(table(), Map.of("select", "*", "id", "eq." + id), ROWS)
			.stream()
			.findFirst();
	}

	public void updateState(UUID id, boolean completed, boolean skipped, OffsetDateTime now) {
		if (smokeMode) {
			ChecklistStepRow old = store.get(id);
			if (old != null) {
				store.put(id, new ChecklistStepRow(old.id(), old.businessId(), old.stepCode(), old.title(),
						old.description(), old.screenCode(), old.targetPath(), old.targetLabel(), old.position(),
						old.required(), completed, completed ? now : null, skipped ? now : null, old.createdAt(), now));
			}
			return;
		}
		Map<String, Object> body = new LinkedHashMap<>();
		body.put("is_completed", completed);
		body.put("completed_at", completed ? now.toString() : null);
		body.put("skipped_at", skipped ? now.toString() : null);
		body.put("updated_at", now.toString());
		supabase.update(table(), Map.of("id", "eq." + id), body);
	}

	/** Điền hướng dẫn tương tác cho các bước đã có từ trước khi bổ sung cột mới. */
	public void updateGuidance(UUID id, String targetPath, String targetLabel, OffsetDateTime now) {
		if (smokeMode) {
			ChecklistStepRow old = store.get(id);
			if (old != null) {
				store.put(id, new ChecklistStepRow(old.id(), old.businessId(), old.stepCode(), old.title(),
						old.description(), old.screenCode(), targetPath, targetLabel, old.position(), old.required(),
						old.completed(), old.completedAt(), old.skippedAt(), old.createdAt(), now));
			}
			return;
		}
		Map<String, Object> body = new LinkedHashMap<>();
		body.put("target_path", targetPath);
		body.put("target_label", targetLabel);
		body.put("updated_at", now.toString());
		try {
			supabase.update(table(), Map.of("id", "eq." + id), body);
		}
		catch (com.cxshield.backend.supabase.SupabaseException ex) {
			if (!"42703".equals(ex.getCode())) {
				throw ex;
			}
		}
	}

	public List<String> defaultStepCodes() {
		return DEFAULT_STEPS;
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record ChecklistStepRow(UUID id, @JsonAlias("business_id") UUID businessId,
			@JsonAlias("step_code") String stepCode, String title, String description,
			@JsonAlias("screen_code") String screenCode, @JsonAlias("target_path") String targetPath,
			@JsonAlias("target_label") String targetLabel, int position, boolean required,
			@JsonAlias("is_completed") boolean completed, @JsonAlias("completed_at") OffsetDateTime completedAt,
			@JsonAlias("skipped_at") OffsetDateTime skippedAt, @JsonAlias("created_at") OffsetDateTime createdAt,
			@JsonAlias("updated_at") OffsetDateTime updatedAt) {
	}
}
