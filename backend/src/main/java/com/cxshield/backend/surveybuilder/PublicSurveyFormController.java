package com.cxshield.backend.surveybuilder;

import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.cxshield.backend.surveybuilder.SurveyBuilderDtos.SubmitSurveyFormRequest;
import com.cxshield.backend.surveybuilder.SurveyBuilderDtos.SubmitSurveyFormResponse;
import com.cxshield.backend.surveybuilder.SurveyBuilderDtos.SurveyTemplateDto;

/**
 * SCRUM-488 (E34.1 / M6-01): Public API cho khách hàng mở và nộp khảo sát nhiều câu hỏi + NPS 0–10.
 */
@RestController
@RequestMapping("/api/v1/public/survey-forms")
public class PublicSurveyFormController {

	private final SurveyBuilderService service;

	public PublicSurveyFormController(SurveyBuilderService service) {
		this.service = service;
	}

	@GetMapping("/{templateId}")
	public SurveyTemplateDto getForm(@PathVariable UUID templateId) {
		return service.getPublicForm(templateId);
	}

	@PostMapping("/{templateId}/submit")
	@ResponseStatus(HttpStatus.CREATED)
	public SubmitSurveyFormResponse submit(
			@PathVariable UUID templateId,
			@RequestBody SubmitSurveyFormRequest request) {
		return service.submitPublicForm(templateId, request);
	}
}
