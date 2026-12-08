package com.cxshield.backend.surveyadvanced.dto;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

/** DTO cho EPIC 33 — tách riêng để không đụng luồng khảo sát 1-5 sao của EPIC 1. */
public final class AdvancedSurveyDtos {

	private AdvancedSurveyDtos() {
	}

	public record CreateTemplateRequest(@NotBlank String name, @NotBlank String displayName, String description,
			String industry) {
	}

	public record UpdateTemplateRequest(@NotBlank String displayName, String description, boolean active) {
	}

	public record TemplateResponse(UUID id, UUID businessId, String name, String displayName, String description,
			String industry, boolean system, boolean active) {
	}

	public record CreateQuestionRequest(@NotBlank String type, @NotBlank String name, String label,
			List<String> options, boolean required, Map<String, Object> logic, Integer minValue, Integer maxValue) {
	}

	public record UpdateQuestionRequest(@NotBlank String name, String label, List<String> options, boolean required,
			Map<String, Object> logic, Integer minValue, Integer maxValue, boolean active) {
	}

	public record QuestionResponse(UUID id, UUID templateId, int position, String type, String name, String label,
			List<String> options, boolean required, Map<String, Object> logic, Integer minValue, Integer maxValue,
			boolean active) {
	}

	public record TemplateDetailResponse(TemplateResponse template, List<QuestionResponse> questions) {
	}

	public record SubmitAnswerRequest(@NotNull UUID sessionId, @NotNull UUID questionId, String answerText,
			BigDecimal valueNumber, List<String> valueOptions) {
	}

	public record SubmitNpsRequest(@NotNull UUID sessionId, @NotNull UUID businessId, UUID branchId,
			@NotNull @Min(0) @Max(10) Integer score) {
	}

	public record NpsResponse(UUID id, UUID sessionId, UUID businessId, UUID branchId, int score, String group,
			OffsetDateTime respondedAt) {
	}

	public record NpsGroupCount(String group, long count) {
	}

	public record NpsSummary(long total, long promoters, long passives, long detractors, double score,
			List<NpsGroupCount> groups) {
	}

	public record NpsBreakdown(String key, long total, double score) {
	}

	public record NpsAnalyticsResponse(NpsSummary overall, List<NpsBreakdown> breakdowns) {
	}

	public record CreateAbTestRequest(@NotBlank String name) {
	}

	public record AbTestResponse(UUID id, UUID businessId, String name, String status) {
	}

	public record CreateVariantRequest(@NotBlank String label, @NotBlank String name, String title, String description,
			@Min(0) @Max(100) int trafficPercent) {
	}

	public record VariantResponse(UUID id, UUID testId, String label, String name, String title, String description,
			int trafficPercent) {
	}

	public record VariantMetricsResponse(UUID variantId, String label, long sessions, long responses,
			double completionRate) {
	}

	public record AbTestMetricsResponse(UUID testId, List<VariantMetricsResponse> variants) {
	}

	public record AssignVariantRequest(@NotNull UUID sessionId, @NotNull UUID variantId) {
	}
}
