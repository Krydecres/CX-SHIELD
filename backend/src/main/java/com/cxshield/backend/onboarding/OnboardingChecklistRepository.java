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
import org.springframework.stereotype.Repository;

import com.cxshield.backend.config.SmokeTestMode;
import com.cxshield.backend.db.Db;
import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/** Kho checklist thiết lập ban đầu (SCRUM-470 / E33.2). */
@Repository
public class OnboardingChecklistRepository {

	private static final List<String> DEFAULT_STEPS = List.of("place", "qr", "alert", "print", "brand", "branch",
			"staff", "funnel", "review");

	private final Db db;
	private final boolean smokeMode;
	private final Map<UUID, ChecklistStepRow> store = new ConcurrentHashMap<>();

	public OnboardingChecklistRepository() {
		this(null, true);
	}

	@Autowired
	public OnboardingChecklistRepository(Db db,
			@Autowired(required = false) SmokeTestMode smokeTestMode) {
		this(db, smokeTestMode != null && smokeTestMode.isEnabled());
	}

	OnboardingChecklistRepository(Db db, boolean smokeMode) {
		this.db = db;
		this.smokeMode = smokeMode || db == null || !db.isEnabled();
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
			db.update(db.service(), "select id from onboarding_checklist_items limit 1");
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
		return db.list(db.service(), ChecklistStepRow.class,
				"select * from " + table() + " where business_id = ? order by position", businessId);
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
			return db.insertReturning(db.service(), ChecklistStepRow.class, table(), body).orElseThrow();
		}
		catch (com.cxshield.backend.db.DatabaseException ex) {
			// Chưa chạy migration target_path/target_label: vẫn tạo được bước.
			if (!"42703".equals(ex.getCode())) {
				throw ex;
			}
			body.remove("target_path");
			body.remove("target_label");
			return db.insertReturning(db.service(), ChecklistStepRow.class, table(), body).orElseThrow();
		}
	}

	public Optional<ChecklistStepRow> findById(UUID id) {
		if (smokeMode) {
			return Optional.ofNullable(store.get(id));
		}
		return db.one(db.service(), ChecklistStepRow.class, "select * from " + table() + " where id = ?", id);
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
		db.updateColumns(db.service(), table(), body, "id = ?", id);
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
			db.updateColumns(db.service(), table(), body, "id = ?", id);
		}
		catch (com.cxshield.backend.db.DatabaseException ex) {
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
