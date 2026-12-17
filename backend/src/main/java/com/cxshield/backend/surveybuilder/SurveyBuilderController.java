package com.cxshield.backend.surveybuilder;

import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.cxshield.backend.surveybuilder.SurveyBuilderDtos.IndustryPresetDto;
import com.cxshield.backend.surveybuilder.SurveyBuilderDtos.SurveyTemplateDto;
import com.cxshield.backend.surveybuilder.SurveyBuilderDtos.SurveyTemplateListResponse;
import com.cxshield.backend.surveybuilder.SurveyBuilderDtos.UpsertSurveyTemplateRequest;

/**
 * SCRUM-488 (E34.1 / D6-07): REST API quản trị bảng khảo sát nhiều câu hỏi & mẫu theo ngành.
 */
@RestController
@RequestMapping("/api/v1/businesses/{businessId}/survey-templates")
public class SurveyBuilderController {

	private final SurveyBuilderService service;

	public SurveyBuilderController(SurveyBuilderService service) {
		this.service = service;
	}

	@GetMapping
	public SurveyTemplateListResponse list(
			@AuthenticationPrincipal Jwt jwt,
			@PathVariable UUID businessId) {
		return service.listTemplates(jwt.getTokenValue(), UUID.fromString(jwt.getSubject()), businessId);
	}

	@GetMapping("/presets")
	public List<IndustryPresetDto> presets(
			@AuthenticationPrincipal Jwt jwt,
			@PathVariable UUID businessId) {
		return service.getPresets(jwt.getTokenValue(), UUID.fromString(jwt.getSubject()), businessId);
	}

	@PostMapping("/from-preset")
	@ResponseStatus(HttpStatus.CREATED)
	public SurveyTemplateDto createFromPreset(
			@AuthenticationPrincipal Jwt jwt,
			@PathVariable UUID businessId,
			@RequestParam String industry,
			@RequestParam(required = false) UUID branchId) {
		return service.createFromPreset(
				jwt.getTokenValue(), UUID.fromString(jwt.getSubject()), businessId, industry, branchId);
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	public SurveyTemplateDto create(
			@AuthenticationPrincipal Jwt jwt,
			@PathVariable UUID businessId,
			@RequestBody UpsertSurveyTemplateRequest request) {
		return service.createTemplate(jwt.getTokenValue(), UUID.fromString(jwt.getSubject()), businessId, request);
	}

	@PutMapping("/{templateId}")
	public SurveyTemplateDto update(
			@AuthenticationPrincipal Jwt jwt,
			@PathVariable UUID businessId,
			@PathVariable UUID templateId,
			@RequestBody UpsertSurveyTemplateRequest request) {
		return service.updateTemplate(
				jwt.getTokenValue(), UUID.fromString(jwt.getSubject()), businessId, templateId, request);
	}

	@DeleteMapping("/{templateId}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	public void delete(
			@AuthenticationPrincipal Jwt jwt,
			@PathVariable UUID businessId,
			@PathVariable UUID templateId) {
		service.deleteTemplate(jwt.getTokenValue(), UUID.fromString(jwt.getSubject()), businessId, templateId);
	}
}
