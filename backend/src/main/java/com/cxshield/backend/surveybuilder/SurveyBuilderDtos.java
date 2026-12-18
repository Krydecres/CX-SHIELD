package com.cxshield.backend.surveybuilder;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * SCRUM-488 (E34.1 / D6-07 & M6-01): DTO cho Trình tạo khảo sát nhiều câu hỏi & mẫu theo ngành.
 */
public final class SurveyBuilderDtos {

	private SurveyBuilderDtos() {
	}

	public static final String TYPE_SINGLE_CHOICE = "SINGLE_CHOICE";
	public static final String TYPE_MULTI_CHOICE = "MULTI_CHOICE";
	public static final String TYPE_RATING_SCALE = "RATING_SCALE";
	public static final String TYPE_TEXT = "TEXT";

	public static final String OP_EQUALS = "EQUALS";
	public static final String OP_CONTAINS = "CONTAINS";
	public static final String OP_LTE = "LTE";
	public static final String OP_GTE = "GTE";

	public record SurveyQuestionDto(
			UUID id,
			int sortOrder,
			String questionText,
			String questionType,
			List<String> options,
			int scaleMin,
			int scaleMax,
			boolean required,
			Integer conditionQuestionOrder,
			String conditionOperator,
			String conditionValue) {
	}

	public record SurveyTemplateDto(
			UUID id,
			UUID businessId,
			UUID branchId,
			String title,
			String description,
			String industry,
			boolean npsEnabled,
			String npsPrompt,
			boolean active,
			int responseCount,
			List<SurveyQuestionDto> questions,
			Instant createdAt,
			Instant updatedAt) {
	}

	public record IndustryPresetDto(
			String industry,
			String label,
			String title,
			String description,
			List<SurveyQuestionDto> questions) {
	}

	public record SurveyTemplateListResponse(
			List<SurveyTemplateDto> items,
			List<IndustryPresetDto> presets,
			boolean canManage) {
	}

	public record UpsertQuestionRequest(
			Integer sortOrder,
			String questionText,
			String questionType,
			List<String> options,
			Integer scaleMin,
			Integer scaleMax,
			Boolean required,
			Integer conditionQuestionOrder,
			String conditionOperator,
			String conditionValue) {
	}

	public record UpsertSurveyTemplateRequest(
			UUID branchId,
			String title,
			String description,
			String industry,
			Boolean npsEnabled,
			String npsPrompt,
			Boolean active,
			List<UpsertQuestionRequest> questions) {
	}

	public record AnswerItemRequest(
			UUID questionId,
			Integer questionOrder,
			List<String> selectedOptions,
			String textValue,
			Integer scaleValue) {
	}

	public record SubmitSurveyFormRequest(
			UUID branchId,
			String respondentName,
			String respondentPhone,
			Integer npsScore,
			List<AnswerItemRequest> answers) {
	}

	public record SubmitSurveyFormResponse(
			UUID submissionId,
			UUID templateId,
			Integer npsScore,
			String npsGroup,
			int answeredCount,
			Instant submittedAt) {
	}
}
