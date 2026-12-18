package com.cxshield.backend.ai;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.cxshield.backend.ai.FeedbackTopicAiService.AnalyzeResult;
import com.cxshield.backend.ai.FeedbackTopicAiService.FeedbackItem;
import com.cxshield.backend.ai.FeedbackTopicAiService.Overview;
import com.cxshield.backend.ai.FeedbackTopicAiService.Report;
import com.cxshield.backend.ai.FeedbackTopicAiService.Topic;

/** D5-03 · AI phân tích phản hồi &amp; nguyên nhân gốc rễ (E11.1). */
@RestController
@RequestMapping("/api/v1/businesses/{businessId}/ai")
public class FeedbackTopicAiController {

	private final FeedbackTopicAiService service;

	public FeedbackTopicAiController(FeedbackTopicAiService service) {
		this.service = service;
	}

	public record TopicRequest(String name, Boolean active) {
	}

	public record FeedbackTopicsRequest(List<UUID> topicIds) {
	}

	@GetMapping("/topics")
	public List<Topic> topics(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID businessId) {
		return service.topics(jwt.getTokenValue(), userId(jwt), businessId);
	}

	@PostMapping("/topics")
	@ResponseStatus(HttpStatus.CREATED)
	public Topic createTopic(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID businessId,
			@RequestBody TopicRequest request) {
		return service.createTopic(jwt.getTokenValue(), userId(jwt), businessId, request == null ? null : request.name());
	}

	@PutMapping("/topics/{topicId}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	public void updateTopic(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID businessId, @PathVariable UUID topicId,
			@RequestBody TopicRequest request) {
		service.updateTopic(jwt.getTokenValue(), userId(jwt), businessId, topicId, request.name(), request.active());
	}

	@GetMapping("/feedback-topics")
	public Overview overview(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID businessId,
			@RequestParam(required = false) UUID branchId,
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
		return service.overview(jwt.getTokenValue(), userId(jwt), businessId, branchId, from, to);
	}

	@GetMapping("/feedback-topics/feedbacks")
	public List<FeedbackItem> feedbacks(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID businessId,
			@RequestParam(required = false) UUID branchId, @RequestParam(required = false) UUID topicId,
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
		return service.feedbacks(jwt.getTokenValue(), userId(jwt), businessId, branchId, topicId, from, to);
	}

	@PostMapping("/feedback-topics/analyze")
	public AnalyzeResult analyze(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID businessId,
			@RequestParam(required = false) UUID branchId,
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
		return service.analyze(jwt.getTokenValue(), userId(jwt), businessId, branchId, from, to);
	}

	@PutMapping("/feedback-topics/feedbacks/{feedbackId}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	public void setTopics(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID businessId,
			@PathVariable UUID feedbackId, @RequestBody FeedbackTopicsRequest request) {
		service.setFeedbackTopics(jwt.getTokenValue(), userId(jwt), businessId, feedbackId,
				request == null ? List.of() : request.topicIds());
	}

	@GetMapping("/root-cause-reports")
	public List<Report> reports(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID businessId) {
		return service.reports(jwt.getTokenValue(), userId(jwt), businessId);
	}

	@PostMapping("/root-cause-reports")
	@ResponseStatus(HttpStatus.CREATED)
	public Report createReport(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID businessId,
			@RequestParam(required = false) String month) {
		return service.rootCauseReport(jwt.getTokenValue(), userId(jwt), businessId, month);
	}

	private static UUID userId(Jwt jwt) {
		return UUID.fromString(jwt.getSubject());
	}

}
