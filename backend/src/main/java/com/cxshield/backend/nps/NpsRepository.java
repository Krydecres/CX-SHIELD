package com.cxshield.backend.nps;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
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
 * SCRUM-489 (E34.2 / D6-08 & M6-01): Kho dữ liệu nps_responses & nps_settings.
 * Hỗ trợ fallback in-memory trong chế độ SmokeTestMode / unit test.
 */
@Repository
public class NpsRepository {

	public static final String DEFAULT_PROMPT =
			"Bạn sẵn sàng giới thiệu chúng tôi cho bạn bè hoặc đồng nghiệp ở mức độ nào (0–10)?";

	private final Db db;
	private final boolean smokeMode;

	private final Map<UUID, SettingsRow> settingsStore = new ConcurrentHashMap<>();
	private final Map<UUID, List<ResponseRow>> responseStore = new ConcurrentHashMap<>();

	public NpsRepository() {
		this(null, true);
	}

	@Autowired
	public NpsRepository(Db db, @Autowired(required = false) SmokeTestMode smokeTestMode) {
		this(db, smokeTestMode != null && smokeTestMode.isEnabled());
	}

	NpsRepository(Db db, boolean smokeMode) {
		this.db = db;
		this.smokeMode = smokeMode || db == null || !db.isEnabled();
	}

	public SettingsRow findSettings(UUID businessId) {
		if (businessId == null) {
			return new SettingsRow(null, true, DEFAULT_PROMPT, Instant.now());
		}
		if (smokeMode) {
			return settingsStore.computeIfAbsent(businessId,
					id -> new SettingsRow(id, true, DEFAULT_PROMPT, Instant.now()));
		}
		try {
			Optional<SettingsRow> row = db.one(db.service(), SettingsRow.class, """
					select business_id, nps_enabled, question_prompt, updated_at
					from nps_settings
					where business_id = ?
					limit 1
					""", businessId);
			return row.orElseGet(() -> new SettingsRow(businessId, true, DEFAULT_PROMPT, Instant.now()));
		} catch (DatabaseException ex) {
			return new SettingsRow(businessId, true, DEFAULT_PROMPT, Instant.now());
		}
	}

	public SettingsRow upsertSettings(UUID businessId, boolean npsEnabled, String questionPrompt, UUID userId) {
		Instant now = Instant.now();
		SettingsRow saved = new SettingsRow(businessId, npsEnabled, questionPrompt, now);
		if (smokeMode) {
			settingsStore.put(businessId, saved);
			return saved;
		}
		db.update(db.service(), """
				insert into nps_settings (business_id, nps_enabled, question_prompt, updated_by, updated_at)
				values (?, ?, ?, ?, ?)
				on conflict (business_id) do update
				set nps_enabled = excluded.nps_enabled,
				    question_prompt = excluded.question_prompt,
				    updated_by = excluded.updated_by,
				    updated_at = excluded.updated_at
				""", businessId, npsEnabled, questionPrompt, userId, now);
		return saved;
	}

	public List<ResponseRow> findResponsesSince(UUID businessId, Instant since) {
		if (businessId == null) {
			return List.of();
		}
		if (smokeMode) {
			ensureDefaultSmokeResponses(businessId);
			return responseStore.getOrDefault(businessId, List.of()).stream()
					.filter(r -> since == null || !r.submittedAt().isBefore(since))
					.sorted(Comparator.comparing(ResponseRow::submittedAt).reversed())
					.toList();
		}
		try {
			return db.list(db.service(), ResponseRow.class, """
					select id, business_id, branch_id, branch_name, customer_name, customer_phone,
					       nps_score, csat_rating, segment, comment_text, submitted_at
					from nps_responses
					where business_id = ? and submitted_at >= ?
					order by submitted_at desc
					""", businessId, since);
		} catch (DatabaseException ex) {
			return List.of();
		}
	}

	public ResponseRow insertResponse(ResponseRow row) {
		Instant now = row.submittedAt() != null ? row.submittedAt() : Instant.now();
		UUID id = row.id() != null ? row.id() : UUID.randomUUID();
		ResponseRow saved = new ResponseRow(
				id,
				row.businessId(),
				row.branchId(),
				row.branchName(),
				row.customerName(),
				row.customerPhone(),
				row.npsScore(),
				row.csatRating(),
				row.segment(),
				row.commentText(),
				now);
		if (smokeMode) {
			ensureDefaultSmokeResponses(row.businessId());
			responseStore.computeIfAbsent(row.businessId(), k -> new ArrayList<>()).add(saved);
			return saved;
		}
		db.update(db.service(), """
				insert into nps_responses (
				    id, business_id, branch_id, branch_name, customer_name, customer_phone,
				    nps_score, csat_rating, segment, comment_text, submitted_at
				) values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
				""",
				saved.id(), saved.businessId(), saved.branchId(), saved.branchName(),
				saved.customerName(), saved.customerPhone(), saved.npsScore(),
				saved.csatRating(), saved.segment(), saved.commentText(), saved.submittedAt());
		return saved;
	}

	void clearAndSeedForTest(UUID businessId, List<ResponseRow> rows) {
		responseStore.put(businessId, new ArrayList<>(rows));
	}

	private void ensureDefaultSmokeResponses(UUID businessId) {
		if (responseStore.containsKey(businessId)) {
			return;
		}
		Instant now = Instant.now();
		UUID br1 = UUID.nameUUIDFromBytes((businessId + ":br1").getBytes());
		UUID br2 = UUID.nameUUIDFromBytes((businessId + ":br2").getBytes());
		List<ResponseRow> seed = new ArrayList<>(List.of(
				new ResponseRow(UUID.randomUUID(), businessId, br1, "Chi nhánh Quận 1", "Nguyễn Lan", "0905111222",
						10, 5, NpsDtos.SEGMENT_PROMOTER, "Dịch vụ tuyệt vời", now.minus(1, ChronoUnit.DAYS)),
				new ResponseRow(UUID.randomUUID(), businessId, br1, "Chi nhánh Quận 1", "Trần Minh", "0905222333",
						9, 5, NpsDtos.SEGMENT_PROMOTER, "Nhân viên nhiệt tình", now.minus(2, ChronoUnit.DAYS)),
				new ResponseRow(UUID.randomUUID(), businessId, br2, "Chi nhánh Quận 3", "Lê Hương", "0905333444",
						8, 4, NpsDtos.SEGMENT_PASSIVE, "Khá ổn", now.minus(3, ChronoUnit.DAYS)),
				new ResponseRow(UUID.randomUUID(), businessId, br2, "Chi nhánh Quận 3", "Phạm Tuấn", "0905444555",
						4, 2, NpsDtos.SEGMENT_DETRACTOR, "Chờ món hơi lâu", now.minus(4, ChronoUnit.DAYS)),
				new ResponseRow(UUID.randomUUID(), businessId, br1, "Chi nhánh Quận 1", "Võ Khoa", "0905666777",
						5, 3, NpsDtos.SEGMENT_DETRACTOR, "Kỳ trước chưa hài lòng", now.minus(35, ChronoUnit.DAYS))
		));
		responseStore.put(businessId, seed);
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record SettingsRow(
			@JsonAlias("business_id") UUID businessId,
			@JsonAlias("nps_enabled") boolean npsEnabled,
			@JsonAlias("question_prompt") String questionPrompt,
			@JsonAlias("updated_at") Instant updatedAt) {
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record ResponseRow(
			UUID id,
			@JsonAlias("business_id") UUID businessId,
			@JsonAlias("branch_id") UUID branchId,
			@JsonAlias("branch_name") String branchName,
			@JsonAlias("customer_name") String customerName,
			@JsonAlias("customer_phone") String customerPhone,
			@JsonAlias("nps_score") int npsScore,
			@JsonAlias("csat_rating") Integer csatRating,
			String segment,
			@JsonAlias("comment_text") String commentText,
			@JsonAlias("submitted_at") Instant submittedAt) {
	}
}
