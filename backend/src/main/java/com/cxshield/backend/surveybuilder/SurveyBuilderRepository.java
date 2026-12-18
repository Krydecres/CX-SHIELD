package com.cxshield.backend.surveybuilder;

import java.time.Instant;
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
 * SCRUM-488 (E34.1 / D6-07 & M6-01): Kho dữ liệu survey_templates, survey_questions, survey_answers.
 * Hỗ trợ fallback in-memory trong chế độ SmokeTestMode / unit test.
 */
@Repository
public class SurveyBuilderRepository {

	private final Db db;
	private final boolean smokeMode;

	private final Map<UUID, TemplateRow> templateStore = new ConcurrentHashMap<>();
	private final Map<UUID, List<QuestionRow>> questionStore = new ConcurrentHashMap<>();
	private final List<AnswerRow> answerStore = new ArrayList<>();

	public SurveyBuilderRepository() {
		this(null, true);
	}

	@Autowired
	public SurveyBuilderRepository(Db db, @Autowired(required = false) SmokeTestMode smokeTestMode) {
		this(db, smokeTestMode != null && smokeTestMode.isEnabled());
	}

	SurveyBuilderRepository(Db db, boolean smokeMode) {
		this.db = db;
		this.smokeMode = smokeMode || db == null || !db.isEnabled();
	}

	public List<TemplateRow> findTemplatesByBusiness(UUID businessId) {
		if (businessId == null) {
			return List.of();
		}
		if (smokeMode) {
			return templateStore.values().stream()
					.filter(t -> businessId.equals(t.businessId()))
					.sorted(Comparator.comparing(TemplateRow::createdAt, Comparator.nullsLast(Comparator.reverseOrder())))
					.toList();
		}
		try {
			return db.list(db.service(), TemplateRow.class, """
					select id, business_id, branch_id, title, description, industry,
					       nps_enabled, nps_prompt, is_active, response_count,
					       created_by, created_at, updated_at
					from survey_templates
					where business_id = ?
					order by created_at desc
					""", businessId);
		} catch (DatabaseException ex) {
			return List.of();
		}
	}

	public Optional<TemplateRow> findTemplateById(UUID templateId) {
		if (templateId == null) {
			return Optional.empty();
		}
		if (smokeMode) {
			return Optional.ofNullable(templateStore.get(templateId));
		}
		try {
			return db.one(db.service(), TemplateRow.class, """
					select id, business_id, branch_id, title, description, industry,
					       nps_enabled, nps_prompt, is_active, response_count,
					       created_by, created_at, updated_at
					from survey_templates
					where id = ?
					limit 1
					""", templateId);
		} catch (DatabaseException ex) {
			return Optional.empty();
		}
	}

	public List<QuestionRow> findQuestionsByTemplate(UUID templateId) {
		if (templateId == null) {
			return List.of();
		}
		if (smokeMode) {
			return questionStore.getOrDefault(templateId, List.of()).stream()
					.sorted(Comparator.comparingInt(QuestionRow::sortOrder))
					.toList();
		}
		try {
			return db.list(db.service(), QuestionRow.class, """
					select id, template_id, sort_order, question_text, question_type,
					       options_json, scale_min, scale_max, is_required,
					       condition_question_order, condition_operator, condition_value
					from survey_questions
					where template_id = ?
					order by sort_order asc
					""", templateId);
		} catch (DatabaseException ex) {
			return List.of();
		}
	}

	public TemplateRow saveTemplateWithQuestions(TemplateRow template, List<QuestionRow> questions, boolean isNew) {
		Instant now = Instant.now();
		UUID templateId = template.id() != null ? template.id() : UUID.randomUUID();
		TemplateRow existing = templateStore.get(templateId);
		Instant createdAt = isNew ? now : (existing != null ? existing.createdAt() : template.createdAt());
		int responseCount = isNew ? 0 : (existing != null ? existing.responseCount() : template.responseCount());

		TemplateRow saved = new TemplateRow(
				templateId,
				template.businessId(),
				template.branchId(),
				template.title(),
				template.description(),
				template.industry(),
				template.npsEnabled(),
				template.npsPrompt(),
				template.isActive(),
				responseCount,
				template.createdBy(),
				createdAt != null ? createdAt : now,
				now);

		List<QuestionRow> normalizedQuestions = new ArrayList<>();
		for (QuestionRow q : questions) {
			normalizedQuestions.add(new QuestionRow(
					q.id() != null ? q.id() : UUID.randomUUID(),
					templateId,
					q.sortOrder(),
					q.questionText(),
					q.questionType(),
					q.optionsJson() != null ? q.optionsJson() : List.of(),
					q.scaleMin(),
					q.scaleMax(),
					q.isRequired(),
					q.conditionQuestionOrder(),
					q.conditionOperator(),
					q.conditionValue()));
		}

		if (smokeMode) {
			templateStore.put(templateId, saved);
			questionStore.put(templateId, List.copyOf(normalizedQuestions));
			return saved;
		}

		if (isNew) {
			db.update(db.service(), """
					insert into survey_templates (
					    id, business_id, branch_id, title, description, industry,
					    nps_enabled, nps_prompt, is_active, response_count,
					    created_by, created_at, updated_at
					) values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
					""",
					saved.id(), saved.businessId(), saved.branchId(), saved.title(), saved.description(),
					saved.industry(), saved.npsEnabled(), saved.npsPrompt(), saved.isActive(),
					saved.responseCount(), saved.createdBy(), saved.createdAt(), saved.updatedAt());
		} else {
			db.update(db.service(), """
					update survey_templates
					set branch_id = ?, title = ?, description = ?, industry = ?,
					    nps_enabled = ?, nps_prompt = ?, is_active = ?, updated_at = ?
					where id = ? and business_id = ?
					""",
					saved.branchId(), saved.title(), saved.description(), saved.industry(),
					saved.npsEnabled(), saved.npsPrompt(), saved.isActive(), saved.updatedAt(),
					saved.id(), saved.businessId());
			db.update(db.service(), "delete from survey_questions where template_id = ?", templateId);
		}

		for (QuestionRow q : normalizedQuestions) {
			db.update(db.service(), """
					insert into survey_questions (
					    id, template_id, sort_order, question_text, question_type,
					    options_json, scale_min, scale_max, is_required,
					    condition_question_order, condition_operator, condition_value
					) values (?, ?, ?, ?, ?, ?::jsonb, ?, ?, ?, ?, ?, ?)
					""",
					q.id(), templateId, q.sortOrder(), q.questionText(), q.questionType(),
					new Db.Json(q.optionsJson()), q.scaleMin(), q.scaleMax(), q.isRequired(),
					q.conditionQuestionOrder(), q.conditionOperator(), q.conditionValue());
		}
		return findTemplateById(templateId).orElse(saved);
	}

	public boolean deleteTemplate(UUID businessId, UUID templateId) {
		if (businessId == null || templateId == null) {
			return false;
		}
		if (smokeMode) {
			TemplateRow existing = templateStore.get(templateId);
			if (existing == null || !businessId.equals(existing.businessId())) {
				return false;
			}
			templateStore.remove(templateId);
			questionStore.remove(templateId);
			return true;
		}
		int deleted = db.update(db.service(),
				"delete from survey_templates where id = ? and business_id = ?",
				templateId, businessId);
		return deleted > 0;
	}

	public AnswerRow insertAnswer(AnswerRow row) {
		Instant now = row.submittedAt() != null ? row.submittedAt() : Instant.now();
		UUID id = row.id() != null ? row.id() : UUID.randomUUID();
		AnswerRow saved = new AnswerRow(
				id,
				row.templateId(),
				row.businessId(),
				row.branchId(),
				row.respondentName(),
				row.respondentPhone(),
				row.npsScore(),
				row.answersJson(),
				now);
		if (smokeMode) {
			synchronized (answerStore) {
				answerStore.add(saved);
			}
			TemplateRow existing = templateStore.get(row.templateId());
			if (existing != null) {
				templateStore.put(existing.id(), new TemplateRow(
						existing.id(), existing.businessId(), existing.branchId(),
						existing.title(), existing.description(), existing.industry(),
						existing.npsEnabled(), existing.npsPrompt(), existing.isActive(),
						existing.responseCount() + 1, existing.createdBy(),
						existing.createdAt(), now));
			}
			return saved;
		}
		db.update(db.service(), """
				insert into survey_answers (
				    id, template_id, business_id, branch_id, respondent_name,
				    respondent_phone, nps_score, answers_json, submitted_at
				) values (?, ?, ?, ?, ?, ?, ?, ?::jsonb, ?)
				""",
				saved.id(), saved.templateId(), saved.businessId(), saved.branchId(),
				saved.respondentName(), saved.respondentPhone(), saved.npsScore(),
				new Db.Json(saved.answersJson()), saved.submittedAt());
		db.update(db.service(), """
				update survey_templates
				set response_count = response_count + 1, updated_at = ?
				where id = ?
				""", now, saved.templateId());
		return saved;
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record TemplateRow(
			UUID id,
			@JsonAlias("business_id") UUID businessId,
			@JsonAlias("branch_id") UUID branchId,
			String title,
			String description,
			String industry,
			@JsonAlias("nps_enabled") boolean npsEnabled,
			@JsonAlias("nps_prompt") String npsPrompt,
			@JsonAlias("is_active") boolean isActive,
			@JsonAlias("response_count") int responseCount,
			@JsonAlias("created_by") UUID createdBy,
			@JsonAlias("created_at") Instant createdAt,
			@JsonAlias("updated_at") Instant updatedAt) {
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record QuestionRow(
			UUID id,
			@JsonAlias("template_id") UUID templateId,
			@JsonAlias("sort_order") int sortOrder,
			@JsonAlias("question_text") String questionText,
			@JsonAlias("question_type") String questionType,
			@JsonAlias("options_json") List<String> optionsJson,
			@JsonAlias("scale_min") int scaleMin,
			@JsonAlias("scale_max") int scaleMax,
			@JsonAlias("is_required") boolean isRequired,
			@JsonAlias("condition_question_order") Integer conditionQuestionOrder,
			@JsonAlias("condition_operator") String conditionOperator,
			@JsonAlias("condition_value") String conditionValue) {
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record AnswerRow(
			UUID id,
			@JsonAlias("template_id") UUID templateId,
			@JsonAlias("business_id") UUID businessId,
			@JsonAlias("branch_id") UUID branchId,
			@JsonAlias("respondent_name") String respondentName,
			@JsonAlias("respondent_phone") String respondentPhone,
			@JsonAlias("nps_score") Integer npsScore,
			@JsonAlias("answers_json") List<Map<String, Object>> answersJson,
			@JsonAlias("submitted_at") Instant submittedAt) {
	}
}
