package com.cxshield.backend.surveyadvanced;

import java.util.List;
import java.util.UUID;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.cxshield.backend.common.ApiResponse;
import com.cxshield.backend.surveyadvanced.dto.AdvancedSurveyDtos.AbTestMetricsResponse;
import com.cxshield.backend.surveyadvanced.dto.AdvancedSurveyDtos.AbTestResponse;
import com.cxshield.backend.surveyadvanced.dto.AdvancedSurveyDtos.AssignVariantRequest;
import com.cxshield.backend.surveyadvanced.dto.AdvancedSurveyDtos.CreateAbTestRequest;
import com.cxshield.backend.surveyadvanced.dto.AdvancedSurveyDtos.CreateQuestionRequest;
import com.cxshield.backend.surveyadvanced.dto.AdvancedSurveyDtos.CreateTemplateRequest;
import com.cxshield.backend.surveyadvanced.dto.AdvancedSurveyDtos.CreateVariantRequest;
import com.cxshield.backend.surveyadvanced.dto.AdvancedSurveyDtos.NpsAnalyticsResponse;
import com.cxshield.backend.surveyadvanced.dto.AdvancedSurveyDtos.NpsResponse;
import com.cxshield.backend.surveyadvanced.dto.AdvancedSurveyDtos.QuestionResponse;
import com.cxshield.backend.surveyadvanced.dto.AdvancedSurveyDtos.SubmitAnswerRequest;
import com.cxshield.backend.surveyadvanced.dto.AdvancedSurveyDtos.SubmitNpsRequest;
import com.cxshield.backend.surveyadvanced.dto.AdvancedSurveyDtos.TemplateDetailResponse;
import com.cxshield.backend.surveyadvanced.dto.AdvancedSurveyDtos.TemplateResponse;
import com.cxshield.backend.surveyadvanced.dto.AdvancedSurveyDtos.UpdateQuestionRequest;
import com.cxshield.backend.surveyadvanced.dto.AdvancedSurveyDtos.UpdateTemplateRequest;
import com.cxshield.backend.surveyadvanced.dto.AdvancedSurveyDtos.VariantResponse;

import jakarta.validation.Valid;

/** EPIC 33 — D1-01 trình tạo khảo sát, D1-02 NPS, D1-03 A/B test. */
@RestController
public class AdvancedSurveyController {

	private final AdvancedSurveyService service;

	public AdvancedSurveyController(AdvancedSurveyService service) {
		this.service = service;
	}

	private static UUID userId(Jwt jwt) {
		return UUID.fromString(jwt.getSubject());
	}

	// ---- E33.1 ----

	@GetMapping("/api/v1/survey-builder/templates")
	public ApiResponse<List<TemplateResponse>> listTemplates(@AuthenticationPrincipal Jwt jwt,
			@RequestParam UUID businessId) {
		return ApiResponse.success(service.listTemplates(jwt.getTokenValue(), userId(jwt), businessId));
	}

	@PostMapping("/api/v1/survey-builder/templates")
	public ApiResponse<TemplateResponse> createTemplate(@AuthenticationPrincipal Jwt jwt, @RequestParam UUID businessId,
			@Valid @RequestBody CreateTemplateRequest request) {
		return ApiResponse.success("Đã tạo mẫu khảo sát.",
				service.createTemplate(jwt.getTokenValue(), userId(jwt), businessId, request));
	}

	@PutMapping("/api/v1/survey-builder/templates/{templateId}")
	public ApiResponse<TemplateResponse> updateTemplate(@AuthenticationPrincipal Jwt jwt, @RequestParam UUID businessId,
			@PathVariable UUID templateId, @Valid @RequestBody UpdateTemplateRequest request) {
		return ApiResponse.success("Đã cập nhật mẫu khảo sát.",
				service.updateTemplate(jwt.getTokenValue(), userId(jwt), businessId, templateId, request));
	}

	@GetMapping("/api/v1/survey-builder/templates/{templateId}/detail")
	public ApiResponse<TemplateDetailResponse> templateDetail(@PathVariable UUID templateId) {
		return ApiResponse.success(service.getTemplateDetail(templateId));
	}

	@GetMapping("/api/v1/public/survey-templates/{templateId}")
	public ApiResponse<TemplateDetailResponse> publicTemplate(@PathVariable UUID templateId) {
		return ApiResponse.success(service.getTemplateDetail(templateId));
	}

	@PostMapping("/api/v1/survey-builder/templates/{templateId}/questions")
	public ApiResponse<QuestionResponse> addQuestion(@AuthenticationPrincipal Jwt jwt, @RequestParam UUID businessId,
			@PathVariable UUID templateId, @Valid @RequestBody CreateQuestionRequest request) {
		return ApiResponse.success("Đã thêm câu hỏi.",
				service.addQuestion(jwt.getTokenValue(), userId(jwt), businessId, templateId, request));
	}

	@PutMapping("/api/v1/survey-builder/questions/{questionId}")
	public ApiResponse<QuestionResponse> updateQuestion(@AuthenticationPrincipal Jwt jwt, @RequestParam UUID businessId,
			@PathVariable UUID questionId, @Valid @RequestBody UpdateQuestionRequest request) {
		return ApiResponse.success("Đã cập nhật câu hỏi.",
				service.updateQuestion(jwt.getTokenValue(), userId(jwt), businessId, questionId, request));
	}

	@PostMapping("/api/v1/public/survey-answers")
	public ApiResponse<Void> submitAnswer(@Valid @RequestBody SubmitAnswerRequest request) {
		service.submitAnswer(request);
		return ApiResponse.success("Đã ghi nhận câu trả lời.", null);
	}

	// ---- E33.2 ----

	@PostMapping("/api/v1/public/survey-nps")
	public ApiResponse<NpsResponse> submitNps(@Valid @RequestBody SubmitNpsRequest request) {
		return ApiResponse.success("Đã ghi nhận điểm NPS.", service.submitNps(request));
	}

	@GetMapping("/api/v1/survey-analytics/nps")
	public ApiResponse<NpsAnalyticsResponse> npsAnalytics(@AuthenticationPrincipal Jwt jwt,
			@RequestParam UUID businessId, @RequestParam(required = false) String from,
			@RequestParam(required = false) String to, @RequestParam(required = false) String groupBy) {
		return ApiResponse.success(service.getNpsAnalytics(jwt.getTokenValue(), userId(jwt), businessId, from, to,
				groupBy));
	}

	// ---- E33.3 ----

	@GetMapping("/api/v1/survey-builder/ab-tests")
	public ApiResponse<List<AbTestResponse>> listAbTests(@AuthenticationPrincipal Jwt jwt,
			@RequestParam UUID businessId) {
		return ApiResponse.success(service.listAbTests(jwt.getTokenValue(), userId(jwt), businessId));
	}

	@PostMapping("/api/v1/survey-builder/ab-tests")
	public ApiResponse<AbTestResponse> createAbTest(@AuthenticationPrincipal Jwt jwt, @RequestParam UUID businessId,
			@Valid @RequestBody CreateAbTestRequest request) {
		return ApiResponse.success("Đã tạo bài A/B test.",
				service.createAbTest(jwt.getTokenValue(), userId(jwt), businessId, request));
	}

	@PutMapping("/api/v1/survey-builder/ab-tests/{testId}/status")
	public ApiResponse<AbTestResponse> setAbTestStatus(@AuthenticationPrincipal Jwt jwt, @RequestParam UUID businessId,
			@PathVariable UUID testId, @RequestParam String status) {
		return ApiResponse.success("Đã cập nhật trạng thái.",
				service.setAbTestStatus(jwt.getTokenValue(), userId(jwt), businessId, testId, status));
	}

	@GetMapping("/api/v1/survey-builder/ab-tests/{testId}/variants")
	public ApiResponse<List<VariantResponse>> listVariants(@PathVariable UUID testId) {
		return ApiResponse.success(service.listVariants(testId));
	}

	@PostMapping("/api/v1/survey-builder/ab-tests/{testId}/variants")
	public ApiResponse<VariantResponse> addVariant(@AuthenticationPrincipal Jwt jwt, @RequestParam UUID businessId,
			@PathVariable UUID testId, @Valid @RequestBody CreateVariantRequest request) {
		return ApiResponse.success("Đã thêm phiên bản.",
				service.addVariant(jwt.getTokenValue(), userId(jwt), businessId, testId, request));
	}

	@GetMapping("/api/v1/public/ab-tests/{testId}/variant")
	public ApiResponse<VariantResponse> chooseVariant(@PathVariable UUID testId) {
		return ApiResponse.success(service.chooseVariant(testId));
	}

	@PostMapping("/api/v1/public/ab-tests/assign")
	public ApiResponse<Void> assignVariant(@Valid @RequestBody AssignVariantRequest request) {
		service.assignVariant(request);
		return ApiResponse.success("Đã gán phiên bản cho phiên khảo sát.", null);
	}

	@GetMapping("/api/v1/survey-builder/ab-tests/{testId}/metrics")
	public ApiResponse<AbTestMetricsResponse> abTestMetrics(@AuthenticationPrincipal Jwt jwt,
			@RequestParam UUID businessId, @PathVariable UUID testId) {
		return ApiResponse.success(service.getAbTestMetrics(jwt.getTokenValue(), userId(jwt), businessId, testId));
	}
}
