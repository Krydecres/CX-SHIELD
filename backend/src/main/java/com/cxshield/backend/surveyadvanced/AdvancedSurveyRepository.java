package com.cxshield.backend.surveyadvanced;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.ArrayList;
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
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

/** Kho dữ liệu EPIC 33: mẫu khảo sát, câu hỏi, câu trả lời, NPS và A/B test. */
@Repository
public class AdvancedSurveyRepository {

	private static final ParameterizedTypeReference<List<TemplateRow>> TEMPLATES = new ParameterizedTypeReference<>() {
	};
	private static final ParameterizedTypeReference<List<QuestionRow>> QUESTIONS = new ParameterizedTypeReference<>() {
	};
	private static final ParameterizedTypeReference<List<AnswerRow>> ANSWERS = new ParameterizedTypeReference<>() {
	};
	private static final ParameterizedTypeReference<List<NpsRow>> NPS_ROWS = new ParameterizedTypeReference<>() {
	};
	private static final ParameterizedTypeReference<List<AbTestRow>> AB_TESTS = new ParameterizedTypeReference<>() {
	};
	private static final ParameterizedTypeReference<List<VariantRow>> VARIANTS = new ParameterizedTypeReference<>() {
	};
	private static final ParameterizedTypeReference<List<SessionRow>> SESSIONS = new ParameterizedTypeReference<>() {
	};

	private final SupabaseAdminClient supabase;
	private final boolean smokeMode;

	private final Map<UUID, TemplateRow> templateStore = new ConcurrentHashMap<>();
	private final Map<UUID, QuestionRow> questionStore = new ConcurrentHashMap<>();
	private final Map<UUID, AnswerRow> answerStore = new ConcurrentHashMap<>();
	private final Map<UUID, NpsRow> npsStore = new ConcurrentHashMap<>();
	private final Map<UUID, AbTestRow> abTestStore = new ConcurrentHashMap<>();
	private final Map<UUID, VariantRow> variantStore = new ConcurrentHashMap<>();
	private final Map<UUID, SessionRow> sessionStore = new ConcurrentHashMap<>();

	public AdvancedSurveyRepository() {
		this(null, true);
	}

	@Autowired
	public AdvancedSurveyRepository(SupabaseAdminClient supabase, @Autowired(required = false) SmokeTestMode smokeTestMode) {
		this(supabase, smokeTestMode != null && smokeTestMode.isEnabled());
	}

	AdvancedSurveyRepository(SupabaseAdminClient supabase, boolean smokeMode) {
		this.supabase = supabase;
		this.smokeMode = smokeMode || supabase == null || !supabase.isEnabled();
	}

	private boolean useStore() {
		return smokeMode;
	}

	// ---- Templates ----

	public List<TemplateRow> findTemplates(UUID businessId, boolean includeSystem) {
		if (useStore()) {
			return templateStore.values()
				.stream()
				.filter(t -> (includeSystem && t.isSystem()) || businessId.equals(t.businessId()))
				.sorted(Comparator.comparing(TemplateRow::name))
				.toList();
		}
		Map<String, String> query = new LinkedHashMap<>();
		query.put("select", "*");
		query.put("is_active", "eq.true");
		if (includeSystem) {
			query.put("or", "(is_system.eq.true,business_id.eq." + businessId + ")");
		}
		else {
			query.put("business_id", "eq." + businessId);
		}
		return supabase.select("survey_templates", query, TEMPLATES);
	}

	public Optional<TemplateRow> findTemplate(UUID id) {
		if (useStore()) {
			return Optional.ofNullable(templateStore.get(id));
		}
		return supabase.select("survey_templates", Map.of("select", "*", "id", "eq." + id), TEMPLATES)
			.stream()
			.findFirst();
	}

	public TemplateRow insertTemplate(TemplateRow row) {
		if (useStore()) {
			templateStore.put(row.id(), row);
			return row;
		}
		return supabase.insert("survey_templates", row, TEMPLATES).getFirst();
	}

	public void updateTemplate(UUID id, String displayName, String description, boolean active) {
		Map<String, Object> body = new LinkedHashMap<>();
		body.put("display_name", displayName);
		body.put("description", description);
		body.put("is_active", active);
		body.put("updated_at", OffsetDateTime.now().toString());
		if (useStore()) {
			TemplateRow old = templateStore.get(id);
			if (old != null) {
				templateStore.put(id, new TemplateRow(old.id(), old.businessId(), old.name(), displayName, description,
						old.industry(), old.isSystem(), active));
			}
			return;
		}
		supabase.update("survey_templates", Map.of("id", "eq." + id), body);
	}

	// ---- Questions ----

	public List<QuestionRow> findQuestions(UUID templateId) {
		if (useStore()) {
			return questionStore.values()
				.stream()
				.filter(q -> templateId.equals(q.templateId()))
				.sorted(Comparator.comparingInt(QuestionRow::position))
				.toList();
		}
		return supabase.select("survey_questions",
				Map.of("select", "*", "template_id", "eq." + templateId, "order", "position.asc"), QUESTIONS);
	}

	public QuestionRow insertQuestion(QuestionRow row) {
		if (useStore()) {
			questionStore.put(row.id(), row);
			return row;
		}
		return supabase.insert("survey_questions", row, QUESTIONS).getFirst();
	}

	public void updateQuestion(UUID id, String name, String label, List<String> options, boolean required,
			Map<String, Object> logic, Integer minValue, Integer maxValue, boolean active) {
		if (useStore()) {
			QuestionRow old = questionStore.get(id);
			if (old != null) {
				questionStore.put(id, new QuestionRow(old.id(), old.templateId(), old.position(), old.type(), name, label,
						options, required, logic, minValue, maxValue, active));
			}
			return;
		}
		Map<String, Object> body = new LinkedHashMap<>();
		body.put("name", name);
		body.put("label", label);
		body.put("options", options);
		body.put("required", required);
		body.put("logic", logic);
		body.put("min_value", minValue);
		body.put("max_value", maxValue);
		body.put("is_active", active);
		supabase.update("survey_questions", Map.of("id", "eq." + id), body);
	}

	public Optional<QuestionRow> findQuestion(UUID id) {
		if (useStore()) {
			return Optional.ofNullable(questionStore.get(id));
		}
		return supabase.select("survey_questions", Map.of("select", "*", "id", "eq." + id), QUESTIONS)
			.stream()
			.findFirst();
	}

	// ---- Answers & NPS ----

	public void insertAnswer(AnswerRow row) {
		if (useStore()) {
			answerStore.put(row.id(), row);
			return;
		}
		supabase.upsert("survey_answers", "session_id,question_id", row);
	}

	public void insertNps(NpsRow row) {
		if (useStore()) {
			npsStore.put(row.id(), row);
			return;
		}
		supabase.upsert("nps_responses", "session_id", row);
	}

	public List<NpsRow> findNps(UUID businessId, OffsetDateTime from, OffsetDateTime to) {
		if (useStore()) {
			return npsStore.values()
				.stream()
				.filter(n -> businessId.equals(n.businessId()) && n.respondedAt() != null
						&& !n.respondedAt().isBefore(from) && !n.respondedAt().isAfter(to))
				.toList();
		}
		Map<String, String> query = new LinkedHashMap<>();
		query.put("select", "*");
		query.put("business_id", "eq." + businessId);
		query.put("responded_at", "gte." + from + ",lte." + to);
		return supabase.select("nps_responses", query, NPS_ROWS);
	}

	// ---- A/B test ----

	public List<AbTestRow> findAbTests(UUID businessId) {
		if (useStore()) {
			return abTestStore.values()
				.stream()
				.filter(t -> businessId.equals(t.businessId()))
				.toList();
		}
		return supabase.select("ai_tests", Map.of("select", "*", "business_id", "eq." + businessId), AB_TESTS);
	}

	public Optional<AbTestRow> findAbTest(UUID id) {
		if (useStore()) {
			return Optional.ofNullable(abTestStore.get(id));
		}
		return supabase.select("ai_tests", Map.of("select", "*", "id", "eq." + id), AB_TESTS)
			.stream()
			.findFirst();
	}

	public AbTestRow insertAbTest(AbTestRow row) {
		if (useStore()) {
			abTestStore.put(row.id(), row);
			return row;
		}
		return supabase.insert("ai_tests", row, AB_TESTS).getFirst();
	}

	public void updateAbTestStatus(UUID id, String status, OffsetDateTime now) {
		if (useStore()) {
			AbTestRow old = abTestStore.get(id);
			if (old != null) {
				abTestStore.put(id, new AbTestRow(old.id(), old.businessId(), old.name(), status, old.createdAt(),
						"RUNNING".equals(status) ? now : old.startedAt(),
						"ENDED".equals(status) ? now : old.endedAt()));
			}
			return;
		}
		Map<String, Object> body = new LinkedHashMap<>();
		body.put("status", status);
		if ("RUNNING".equals(status)) {
			body.put("started_at", now.toString());
		}
		if ("ENDED".equals(status)) {
			body.put("ended_at", now.toString());
		}
		supabase.update("ai_tests", Map.of("id", "eq." + id), body);
	}

	public List<VariantRow> findVariants(UUID testId) {
		if (useStore()) {
			return variantStore.values().stream().filter(v -> testId.equals(v.testId())).toList();
		}
		return supabase.select("ai_test_variants", Map.of("select", "*", "ai_test_id", "eq." + testId), VARIANTS);
	}

	public VariantRow insertVariant(VariantRow row) {
		if (useStore()) {
			variantStore.put(row.id(), row);
			return row;
		}
		return supabase.insert("ai_test_variants", row, VARIANTS).getFirst();
	}

	public Optional<VariantRow> findVariant(UUID id) {
		if (useStore()) {
			return Optional.ofNullable(variantStore.get(id));
		}
		return supabase.select("ai_test_variants", Map.of("select", "*", "id", "eq." + id), VARIANTS)
			.stream()
			.findFirst();
	}

	public void assignVariant(UUID sessionId, UUID variantId) {
		if (useStore()) {
			SessionRow old = sessionStore.get(sessionId);
			sessionStore.put(sessionId,
					new SessionRow(sessionId, old == null ? null : old.businessId(), variantId,
							old == null ? null : old.redirectClickedAt()));
			return;
		}
		supabase.update("survey_sessions", Map.of("id", "eq." + sessionId),
				Map.of("variant_id", variantId.toString()));
	}

	public List<SessionRow> findSessionsByVariant(UUID testId) {
		List<UUID> variantIds = findVariants(testId).stream().map(VariantRow::id).toList();
		if (useStore()) {
			return sessionStore.values()
				.stream()
				.filter(s -> s.variantId() != null && variantIds.contains(s.variantId()))
				.toList();
		}
		if (variantIds.isEmpty()) {
			return List.of();
		}
		return supabase.select("survey_sessions",
				Map.of("select", "id,business_id,variant_id,redirect_clicked_at", "variant_id",
						"in.(" + String.join(",", variantIds.stream().map(UUID::toString).toList()) + ")"),
				SESSIONS);
	}

	public long countAnswersBySession(UUID sessionId) {
		if (useStore()) {
			return answerStore.values().stream().filter(a -> sessionId.equals(a.sessionId())).count();
		}
		return supabase.select("survey_answers", Map.of("select", "id", "session_id", "eq." + sessionId), ANSWERS)
			.size();
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record TemplateRow(UUID id, @JsonProperty("business_id") UUID businessId, String name,
			@JsonProperty("display_name") String displayName, String description, String industry,
			@JsonProperty("is_system") boolean isSystem, @JsonProperty("is_active") boolean active) {
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record QuestionRow(UUID id, @JsonProperty("template_id") UUID templateId, int position, String type,
			String name, String label, List<String> options, boolean required, Map<String, Object> logic,
			@JsonProperty("min_value") Integer minValue, @JsonProperty("max_value") Integer maxValue,
			@JsonProperty("is_active") boolean active) {
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record AnswerRow(UUID id, @JsonProperty("session_id") UUID sessionId,
			@JsonProperty("question_id") UUID questionId, @JsonProperty("answer_text") String answerText,
			@JsonProperty("value_number") BigDecimal valueNumber,
			@JsonProperty("value_options") List<String> valueOptions) {
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record NpsRow(UUID id, @JsonProperty("session_id") UUID sessionId,
			@JsonProperty("business_id") UUID businessId, @JsonProperty("branch_id") UUID branchId, int score,
			@JsonProperty("nps_group") String group, @JsonProperty("responded_at") OffsetDateTime respondedAt) {
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record AbTestRow(UUID id, @JsonProperty("business_id") UUID businessId, String name, String status,
			@JsonProperty("created_at") OffsetDateTime createdAt, @JsonProperty("started_at") OffsetDateTime startedAt,
			@JsonProperty("ended_at") OffsetDateTime endedAt) {
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record VariantRow(UUID id, @JsonProperty("ai_test_id") UUID testId, String label, String name, String title,
			String description, @JsonProperty("traffic_percent") int trafficPercent) {
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record SessionRow(UUID id, @JsonProperty("business_id") UUID businessId,
			@JsonProperty("variant_id") UUID variantId,
			@JsonProperty("redirect_clicked_at") OffsetDateTime redirectClickedAt) {
	}
}
