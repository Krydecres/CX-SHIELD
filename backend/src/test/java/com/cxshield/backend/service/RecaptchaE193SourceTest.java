package com.cxshield.backend.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import com.cxshield.backend.config.CxShieldProperties;
import com.cxshield.backend.dto.FeedbackRequestDto;
import com.cxshield.backend.entity.SurveyResponse;
import com.cxshield.backend.entity.SurveySession;
import com.cxshield.backend.repository.FeedbackRepository;
import com.cxshield.backend.repository.FeedbackTopicLinkRepository;
import com.cxshield.backend.repository.FeedbackTopicRepository;
import com.cxshield.backend.repository.SurveyResponseRepository;
import com.cxshield.backend.repository.SurveySessionRepository;
import com.cxshield.backend.service.impl.FeedbackServiceImpl;

/**
 * SCRUM-371: [E19.3] Kiểm thử mã nguồn tích hợp reCAPTCHA v3 (qa-wb).
 * Story cha: SCRUM-168 | Task code: SCRUM-279.
 */
class RecaptchaE193SourceTest {

	private static final String SITEVERIFY_URL = "https://www.google.com/recaptcha/api/siteverify";

	private CxShieldProperties props(boolean enabled, String secret, double minScore, List<String> hosts) {
		return new CxShieldProperties(null, null, null, null, null, null,
				new CxShieldProperties.Recaptcha(enabled, secret, minScore, hosts));
	}

	@Test
	@DisplayName("TC-01: Giá trị biên score == minScore (0.50) và hostname không phân biệt hoa thường -> PASS")
	void acceptsExactBoundaryScoreAndCaseInsensitiveHostname() {
		RestClient.Builder builder = RestClient.builder();
		MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
		server.expect(requestTo(SITEVERIFY_URL))
			.andRespond(withSuccess(
					"{\"success\":true,\"score\":0.5,\"action\":\"submit_feedback\",\"hostname\":\"APP.CXSHIELD.VN\"}",
					MediaType.APPLICATION_JSON));

		RecaptchaService service = new RecaptchaService(
				props(true, "test-secret", 0.5, List.of("app.cxshield.vn")), builder);
		Optional<BigDecimal> score = service.verify("boundary-token", RecaptchaService.ACTION_SUBMIT_FEEDBACK);
		assertThat(score).contains(new BigDecimal("0.50"));
		server.verify();
	}

	@Test
	@DisplayName("TC-02: Từ chối khi Google trả về score=null dù success=true")
	void rejectsNullScoreEvenWhenSuccessTrue() {
		RestClient.Builder builder = RestClient.builder();
		MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
		server.expect(requestTo(SITEVERIFY_URL))
			.andRespond(withSuccess(
					"{\"success\":true,\"score\":null,\"action\":\"submit_feedback\",\"hostname\":\"localhost\"}",
					MediaType.APPLICATION_JSON));

		RecaptchaService service = new RecaptchaService(
				props(true, "test-secret", 0.5, List.of("localhost")), builder);
		assertThatThrownBy(() -> service.verify("null-score-token", RecaptchaService.ACTION_SUBMIT_FEEDBACK))
			.isInstanceOf(IllegalArgumentException.class)
			.hasMessageContaining("reCAPTCHA");
		server.verify();
	}

	@Test
	@DisplayName("TC-03: FeedbackServiceImpl lưu recaptcha_score vào survey_sessions khi verify trả về điểm")
	void persistsRecaptchaScoreIntoSurveySession() {
		UUID responseId = UUID.randomUUID();
		UUID sessionId = UUID.randomUUID();
		UUID businessId = UUID.randomUUID();
		UUID branchId = UUID.randomUUID();

		FeedbackRepository feedbackRepo = mock(FeedbackRepository.class);
		FeedbackTopicRepository topicRepo = mock(FeedbackTopicRepository.class);
		FeedbackTopicLinkRepository linkRepo = mock(FeedbackTopicLinkRepository.class);
		SurveyResponseRepository responseRepo = mock(SurveyResponseRepository.class);
		SurveySessionRepository sessionRepo = mock(SurveySessionRepository.class);
		ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);
		RecaptchaService recaptcha = mock(RecaptchaService.class);

		SurveyResponse response = new SurveyResponse();
		response.setId(responseId);
		response.setSessionId(sessionId);
		response.setStarRating(2);
		when(responseRepo.findById(responseId)).thenReturn(Optional.of(response));

		SurveySession session = new SurveySession();
		session.setId(sessionId);
		session.setBusinessId(businessId);
		session.setBranchId(branchId);
		when(sessionRepo.findById(sessionId)).thenReturn(Optional.of(session));
		when(feedbackRepo.findByResponseId(responseId)).thenReturn(Optional.empty());
		when(recaptcha.verify("valid-token", RecaptchaService.ACTION_SUBMIT_FEEDBACK))
			.thenReturn(Optional.of(new BigDecimal("0.92")));

		FeedbackServiceImpl service = new FeedbackServiceImpl(
				feedbackRepo, topicRepo, linkRepo, responseRepo, sessionRepo, events, recaptcha);
		FeedbackRequestDto dto = new FeedbackRequestDto();
		dto.setResponseId(responseId);
		dto.setCommentText("Góp ý có reCAPTCHA");
		dto.setRecaptchaToken("valid-token");

		service.submitFeedback(dto);

		assertThat(session.getRecaptchaScore()).isEqualByComparingTo("0.92");
		verify(sessionRepo).save(any(SurveySession.class));
	}

}
