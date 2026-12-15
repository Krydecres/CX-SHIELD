package com.cxshield.backend.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationEventPublisher;

import com.cxshield.backend.dto.FeedbackResponseDto;
import com.cxshield.backend.entity.Feedback;
import com.cxshield.backend.entity.SurveyResponse;
import com.cxshield.backend.entity.SurveySession;
import com.cxshield.backend.event.FeedbackCreatedEvent;
import com.cxshield.backend.repository.FeedbackRepository;
import com.cxshield.backend.repository.FeedbackTopicLinkRepository;
import com.cxshield.backend.repository.FeedbackTopicRepository;
import com.cxshield.backend.repository.SurveyResponseRepository;
import com.cxshield.backend.repository.SurveySessionRepository;
import com.cxshield.backend.service.RecaptchaService;

/**
 * QA White-Box Test Suite — SCRUM-326 (E26.1: Nut goi khan cap & yeu cau goi lai).
 */
class Scrum326UrgentCallbackWbTest {

	private FeedbackRepository feedbackRepository;
	private SurveyResponseRepository responseRepository;
	private SurveySessionRepository sessionRepository;
	private ApplicationEventPublisher eventPublisher;
	private FeedbackServiceImpl service;

	private final UUID businessId = UUID.randomUUID();
	private final UUID branchId = UUID.randomUUID();
	private final UUID sessionId = UUID.randomUUID();
	private final UUID responseId = UUID.randomUUID();

	@BeforeEach
	void setUp() {
		feedbackRepository = mock(FeedbackRepository.class);
		responseRepository = mock(SurveyResponseRepository.class);
		sessionRepository = mock(SurveySessionRepository.class);
		eventPublisher = mock(ApplicationEventPublisher.class);
		service = new FeedbackServiceImpl(
				feedbackRepository,
				mock(FeedbackTopicRepository.class),
				mock(FeedbackTopicLinkRepository.class),
				responseRepository,
				sessionRepository,
				eventPublisher,
				mock(RecaptchaService.class));
	}

	private void stubResponseAndSession(int stars) {
		SurveyResponse resp = new SurveyResponse();
		resp.setId(responseId);
		resp.setSessionId(sessionId);
		resp.setStarRating(stars);
		SurveySession session = new SurveySession();
		session.setId(sessionId);
		session.setBusinessId(businessId);
		session.setBranchId(branchId);
		when(responseRepository.findById(responseId)).thenReturn(Optional.of(resp));
		when(sessionRepository.findById(sessionId)).thenReturn(Optional.of(session));
		when(feedbackRepository.save(any(Feedback.class))).thenAnswer(inv -> {
			Feedback f = inv.getArgument(0);
			if (f.getId() == null) {
				f.setId(UUID.randomUUID());
			}
			return f;
		});
	}

	@Test
	void tc01_validVnPhoneCreatesUrgentFeedbackAndPublishesUrgentEvent() {
		stubResponseAndSession(1);
		when(feedbackRepository.findByResponseId(responseId)).thenReturn(Optional.empty());

		FeedbackResponseDto dto = service.requestUrgentCallback(responseId, "0909-888.777");

		assertThat(dto.getTargetScreen()).isEqualTo("M1-05");
		assertThat(dto.getStatus()).isEqualTo("NEW");

		ArgumentCaptor<Feedback> fbCap = ArgumentCaptor.forClass(Feedback.class);
		verify(feedbackRepository).save(fbCap.capture());
		Feedback saved = fbCap.getValue();
		assertThat(saved.getBusinessId()).isEqualTo(businessId);
		assertThat(saved.getBranchId()).isEqualTo(branchId);
		assertThat(saved.getCustomerPhone()).isEqualTo("0909888777");
		assertThat(saved.isUrgentCallback()).isTrue();
		assertThat(saved.getUrgencyLevel()).isEqualTo(3);
		assertThat(saved.getContactPurpose()).isEqualTo("CUSTOMER_CARE");
		assertThat(saved.getConsentAt()).isNotNull();

		ArgumentCaptor<FeedbackCreatedEvent> evCap = ArgumentCaptor.forClass(FeedbackCreatedEvent.class);
		verify(eventPublisher, times(1)).publishEvent(evCap.capture());
		assertThat(evCap.getValue().getStarRating()).isEqualTo(1);
		assertThat(evCap.getValue().isUrgentCallback()).isTrue();
	}

	@Test
	void tc02_internationalPlus84PhoneAccepted() {
		stubResponseAndSession(1);
		when(feedbackRepository.findByResponseId(responseId)).thenReturn(Optional.empty());

		FeedbackResponseDto dto = service.requestUrgentCallback(responseId, "+84909888777");

		assertThat(dto.getTargetScreen()).isEqualTo("M1-05");
		ArgumentCaptor<Feedback> fbCap = ArgumentCaptor.forClass(Feedback.class);
		verify(feedbackRepository).save(fbCap.capture());
		assertThat(fbCap.getValue().getCustomerPhone()).isEqualTo("+84909888777");
	}

	@Test
	void tc03_duplicateSamePhoneIsIdempotentAndDoesNotRepublishEvent() {
		stubResponseAndSession(1);
		Feedback existing = new Feedback();
		existing.setId(UUID.randomUUID());
		existing.setResponseId(responseId);
		existing.setUrgentCallback(true);
		existing.setCustomerPhone("0909888777");
		existing.setStatus("NEW");
		when(feedbackRepository.findByResponseId(responseId)).thenReturn(Optional.of(existing));

		service.requestUrgentCallback(responseId, "0909888777");

		verify(feedbackRepository).save(existing);
		verify(eventPublisher, never()).publishEvent(any());
	}

	@Test
	void tc04_newPhoneOnExistingUrgentFeedbackUpdatesAndPublishesEvent() {
		stubResponseAndSession(1);
		Feedback existing = new Feedback();
		existing.setId(UUID.randomUUID());
		existing.setResponseId(responseId);
		existing.setUrgentCallback(true);
		existing.setCustomerPhone("0909111222");
		existing.setStatus("IN_PROGRESS");
		when(feedbackRepository.findByResponseId(responseId)).thenReturn(Optional.of(existing));

		FeedbackResponseDto dto = service.requestUrgentCallback(responseId, "0909888777");

		assertThat(dto.getStatus()).isEqualTo("IN_PROGRESS");
		assertThat(existing.getCustomerPhone()).isEqualTo("0909888777");
		verify(eventPublisher, times(1)).publishEvent(any(FeedbackCreatedEvent.class));
	}

	@Test
	void tc05_nullResponseIdThrowsIllegalArgument() {
		assertThatThrownBy(() -> service.requestUrgentCallback(null, "0909888777"))
			.isInstanceOf(IllegalArgumentException.class)
			.hasMessageContaining("responseId");
	}

	@Test
	void tc06_invalidPhoneFormatsRejected() {
		for (String bad : new String[] { null, "", "   ", "12345", "0123456789", "090988877a", "+1909888777" }) {
			assertThatThrownBy(() -> service.requestUrgentCallback(responseId, bad))
				.as("Expected rejection for phone: %s", bad)
				.isInstanceOf(IllegalArgumentException.class);
		}
		verify(feedbackRepository, never()).save(any());
	}

	@Test
	void tc07_missingSurveyResponseOrSessionRejected() {
		when(responseRepository.findById(responseId)).thenReturn(Optional.empty());
		assertThatThrownBy(() -> service.requestUrgentCallback(responseId, "0909888777"))
			.isInstanceOf(IllegalArgumentException.class);

		SurveyResponse resp = new SurveyResponse();
		resp.setId(responseId);
		resp.setSessionId(sessionId);
		when(responseRepository.findById(responseId)).thenReturn(Optional.of(resp));
		when(sessionRepository.findById(sessionId)).thenReturn(Optional.empty());
		assertThatThrownBy(() -> service.requestUrgentCallback(responseId, "0909888777"))
			.isInstanceOf(IllegalArgumentException.class);
	}

}
