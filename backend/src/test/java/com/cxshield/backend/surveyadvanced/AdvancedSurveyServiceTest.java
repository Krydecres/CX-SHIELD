package com.cxshield.backend.surveyadvanced;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.cxshield.backend.account.AccountRepository;
import com.cxshield.backend.account.AccountRepository.BusinessRow;
import com.cxshield.backend.account.AccountRepository.MembershipRow;
import com.cxshield.backend.account.AccountRepository.RoleRef;
import com.cxshield.backend.entity.SurveySession;
import com.cxshield.backend.repository.SurveySessionRepository;
import com.cxshield.backend.surveyadvanced.dto.AdvancedSurveyDtos.AbTestMetricsResponse;
import com.cxshield.backend.surveyadvanced.dto.AdvancedSurveyDtos.AbTestResponse;
import com.cxshield.backend.surveyadvanced.dto.AdvancedSurveyDtos.CreateQuestionRequest;
import com.cxshield.backend.surveyadvanced.dto.AdvancedSurveyDtos.CreateTemplateRequest;
import com.cxshield.backend.surveyadvanced.dto.AdvancedSurveyDtos.CreateVariantRequest;
import com.cxshield.backend.surveyadvanced.dto.AdvancedSurveyDtos.NpsAnalyticsResponse;
import com.cxshield.backend.surveyadvanced.dto.AdvancedSurveyDtos.NpsResponse;
import com.cxshield.backend.surveyadvanced.dto.AdvancedSurveyDtos.SubmitNpsRequest;
import com.cxshield.backend.surveyadvanced.dto.AdvancedSurveyDtos.TemplateResponse;

@ExtendWith(MockitoExtension.class)
class AdvancedSurveyServiceTest {

	@Mock
	private AccountRepository accountRepository;

	@Mock
	private SurveySessionRepository sessionRepository;

	private AdvancedSurveyRepository repository;
	private AdvancedSurveyService service;

	private final UUID userId = UUID.randomUUID();
	private final UUID businessId = UUID.randomUUID();
	private final UUID branchA = UUID.randomUUID();
	private final UUID branchB = UUID.randomUUID();
	private final String token = "test-jwt";

	@BeforeEach
	void setUp() {
		repository = new AdvancedSurveyRepository(null, true);
		service = new AdvancedSurveyService(repository, accountRepository, sessionRepository,
				Clock.fixed(Instant.parse("2026-12-08T10:00:00Z"), ZoneOffset.UTC));
	}

	private void mockMembership(String role) {
		when(accountRepository.findActiveMemberships(token, userId)).thenReturn(List.of(new MembershipRow(
				UUID.randomUUID(), businessId, "ACTIVE", new RoleRef(role),
				new BusinessRow(businessId, "Maison", "Maison Coffee", "F&B", "0901234567", null, "#1E40AF"))));
	}

	private void mockSession(UUID sessionId) {
		SurveySession session = new SurveySession();
		session.setId(sessionId);
		when(sessionRepository.findById(sessionId)).thenReturn(Optional.of(session));
	}

	@Test
	void e33_1_ownerCreatesTemplateAndAddsQuestions() {
		mockMembership("OWNER");
		TemplateResponse template = service.createTemplate(token, userId, businessId,
				new CreateTemplateRequest("custom_v1", "Khảo sát nha khoa", null, "Nha khoa"));
		assertThat(template.displayName()).isEqualTo("Khảo sát nha khoa");
		assertThat(template.system()).isFalse();

		service.addQuestion(token, userId, businessId, template.id(),
				new CreateQuestionRequest("NPS", "diem_nps", "Bạn chấm bao nhiêu?", List.of(), false, null, 0, 10));
		service.addQuestion(token, userId, businessId, template.id(),
				new CreateQuestionRequest("TEXT", "ly_do", "Lý do?", List.of(), false, null, null, null));

		var detail = service.getTemplateDetail(template.id());
		assertThat(detail.questions()).hasSize(2);
		assertThat(detail.questions().get(0).position()).isEqualTo(1);
		assertThat(detail.questions().get(1).position()).isEqualTo(2);
		assertThat(detail.questions().get(0).type()).isEqualTo("NPS");
	}

	@Test
	void e33_1_nonOwnerCannotCreateTemplate() {
		mockMembership("STAFF");
		assertThatThrownBy(() -> service.createTemplate(token, userId, businessId,
				new CreateTemplateRequest("custom_v1", "Khảo sát", null, null)))
			.hasMessageContaining("chủ cơ sở");
	}

	@Test
	void e33_2_npsGroupsAndComputesScoreByBranch() {
		mockMembership("OWNER");
		submitNps(10, branchA);
		submitNps(9, branchA);
		submitNps(8, branchB);
		submitNps(3, branchB);

		NpsAnalyticsResponse analytics = service.getNpsAnalytics(token, userId, businessId, null, null, "BRANCH");

		assertThat(analytics.overall().total()).isEqualTo(4);
		assertThat(analytics.overall().promoters()).isEqualTo(2);
		assertThat(analytics.overall().passives()).isEqualTo(1);
		assertThat(analytics.overall().detractors()).isEqualTo(1);
		assertThat(analytics.overall().score()).isEqualTo(25.0);
		assertThat(analytics.breakdowns()).hasSize(2);
		assertThat(analytics.breakdowns()).anySatisfy(b -> {
			assertThat(b.key()).isEqualTo(branchA.toString());
			assertThat(b.score()).isEqualTo(100.0);
		});
	}

	@Test
	void e33_2_invalidScoreIsRejectedByGrouping() {
		assertThat(AdvancedSurveyService.npsGroup(10)).isEqualTo("PROMOTER");
		assertThat(AdvancedSurveyService.npsGroup(7)).isEqualTo("PASSIVE");
		assertThat(AdvancedSurveyService.npsGroup(6)).isEqualTo("DETRACTOR");
		assertThat(AdvancedSurveyService.npsGroup(0)).isEqualTo("DETRACTOR");
	}

	@Test
	void e33_3_abTestAssignsVariantAndReportsMetrics() {
		mockMembership("OWNER");
		AbTestResponse test = service.createAbTest(token, userId, businessId,
				new com.cxshield.backend.surveyadvanced.dto.AdvancedSurveyDtos.CreateAbTestRequest("Lời mời A/B"));
		var variantA = service.addVariant(token, userId, businessId, test.id(),
				new CreateVariantRequest("A", "Bản A", "Đánh giá ngay", null, 50));
		var variantB = service.addVariant(token, userId, businessId, test.id(),
				new CreateVariantRequest("B", "Bản B", "Chia sẻ trải nghiệm", null, 50));

		service.setAbTestStatus(token, userId, businessId, test.id(), "RUNNING");
		assertThat(service.listVariants(test.id())).hasSize(2);

		UUID activeSession = UUID.randomUUID();
		UUID otherSession = UUID.randomUUID();
		mockSession(activeSession);
		mockSession(otherSession);
		service.assignVariant(new com.cxshield.backend.surveyadvanced.dto.AdvancedSurveyDtos.AssignVariantRequest(
				activeSession, variantA.id()));
		service.assignVariant(new com.cxshield.backend.surveyadvanced.dto.AdvancedSurveyDtos.AssignVariantRequest(
				otherSession, variantB.id()));

		AbTestMetricsResponse metrics = service.getAbTestMetrics(token, userId, businessId, test.id());
		assertThat(metrics.variants()).hasSize(2);
		assertThat(metrics.variants().stream().mapToLong(v -> v.sessions()).sum()).isEqualTo(2);
	}

	private NpsResponse submitNps(int score, UUID branchId) {
		UUID sessionId = UUID.randomUUID();
		mockSession(sessionId);
		return service.submitNps(new SubmitNpsRequest(sessionId, businessId, branchId, score));
	}
}
