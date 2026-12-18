package com.cxshield.backend.surveybuilder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import com.cxshield.backend.account.AccountRepository;
import com.cxshield.backend.account.AccountRepository.BusinessRow;
import com.cxshield.backend.account.AccountRepository.MembershipRow;
import com.cxshield.backend.account.AccountRepository.RoleRef;
import com.cxshield.backend.common.ApiException;
import com.cxshield.backend.surveybuilder.SurveyBuilderDtos.AnswerItemRequest;
import com.cxshield.backend.surveybuilder.SurveyBuilderDtos.SubmitSurveyFormRequest;
import com.cxshield.backend.surveybuilder.SurveyBuilderDtos.SubmitSurveyFormResponse;
import com.cxshield.backend.surveybuilder.SurveyBuilderDtos.SurveyTemplateDto;
import com.cxshield.backend.surveybuilder.SurveyBuilderDtos.SurveyTemplateListResponse;
import com.cxshield.backend.surveybuilder.SurveyBuilderDtos.UpsertQuestionRequest;
import com.cxshield.backend.surveybuilder.SurveyBuilderDtos.UpsertSurveyTemplateRequest;

class SurveyBuilderServiceTest {

	private AccountRepository accountRepository;
	private SurveyBuilderRepository repository;
	private SurveyBuilderService service;

	private UUID ownerId;
	private UUID staffId;
	private UUID businessId;

	@BeforeEach
	void setUp() {
		accountRepository = mock(AccountRepository.class);
		repository = new SurveyBuilderRepository();
		service = new SurveyBuilderService(accountRepository, repository);

		ownerId = UUID.randomUUID();
		staffId = UUID.randomUUID();
		businessId = UUID.randomUUID();

		BusinessRow biz = new BusinessRow(businessId, "Nha Khoa Tâm Đức", "Nha Khoa Tâm Đức", "DENTAL",
				"0909123456", null, "#0F766E");
		when(accountRepository.findActiveMemberships("owner-token", ownerId))
				.thenReturn(List.of(new MembershipRow(UUID.randomUUID(), businessId, "ACTIVE",
						new RoleRef("OWNER"), biz)));
		when(accountRepository.findActiveMemberships("staff-token", staffId))
				.thenReturn(List.of(new MembershipRow(UUID.randomUUID(), businessId, "ACTIVE",
						new RoleRef("STAFF"), biz)));
	}

	@Test
	void presetsCoverAllFourIndustriesAndOwnerCanInstantiatePreset() {
		SurveyTemplateListResponse initial = service.listTemplates("owner-token", ownerId, businessId);
		assertThat(initial.presets()).extracting("industry")
				.containsExactly("DENTAL", "SPA", "FNB", "HOTEL");

		SurveyTemplateDto dental = service.createFromPreset("owner-token", ownerId, businessId, "DENTAL", null);
		assertThat(dental.id()).isNotNull();
		assertThat(dental.industry()).isEqualTo("DENTAL");
		assertThat(dental.questions()).hasSize(4);
		assertThat(dental.questions().get(2).conditionQuestionOrder()).isEqualTo(2);
		assertThat(dental.questions().get(2).conditionOperator()).isEqualTo("LTE");
		assertThat(dental.questions().get(2).conditionValue()).isEqualTo("3");
	}

	@Test
	void conditionalQuestionSkipsRequiredCheckWhenHiddenAndEnforcesWhenVisible() {
		SurveyTemplateDto dental = service.createFromPreset("owner-token", ownerId, businessId, "DENTAL", null);

		// Case 1: Rating = 5 (> 3) => Question 3 (conditional on Q2 <= 3) is hidden and NOT required
		SubmitSurveyFormResponse happyRes = service.submitPublicForm(dental.id(), new SubmitSurveyFormRequest(
				null,
				"Khách Hài Lòng",
				"0905111222",
				10,
				List.of(
						new AnswerItemRequest(null, 1, List.of("Khám & Lấy cao răng"), null, null),
						new AnswerItemRequest(null, 2, null, null, 5),
						new AnswerItemRequest(null, 4, List.of("Bác sĩ tư vấn rõ ràng", "Phòng khám sạch sẽ"), null, null))));
		assertThat(happyRes.npsGroup()).isEqualTo("PROMOTER");
		assertThat(happyRes.answeredCount()).isEqualTo(3);

		// Case 2: Rating = 2 (<= 3) => Question 3 becomes visible & required -> missing Q3 throws 422
		assertThatThrownBy(() -> service.submitPublicForm(dental.id(), new SubmitSurveyFormRequest(
				null,
				"Khách Đau",
				"0905333444",
				4,
				List.of(
						new AnswerItemRequest(null, 1, List.of("Trám / Nhổ răng"), null, null),
						new AnswerItemRequest(null, 2, null, null, 2)))))
				.isInstanceOf(ApiException.class)
				.satisfies(ex -> assertThat(((ApiException) ex).getStatus()).isEqualTo(HttpStatus.UNPROCESSABLE_ENTITY));

		// Case 3: Rating = 2 with Q3 answered -> succeeds and increments responseCount to 2
		SubmitSurveyFormResponse sadRes = service.submitPublicForm(dental.id(), new SubmitSurveyFormRequest(
				null,
				"Khách Đau",
				"0905333444",
				4,
				List.of(
						new AnswerItemRequest(null, 1, List.of("Trám / Nhổ răng"), null, null),
						new AnswerItemRequest(null, 2, null, null, 2),
						new AnswerItemRequest(null, 3, null, "Tiêm tê hơi buốt", null))));
		assertThat(sadRes.npsGroup()).isEqualTo("DETRACTOR");
		assertThat(service.getPublicForm(dental.id()).responseCount()).isEqualTo(2);
	}

	@Test
	void validatesForwardConditionAndChoiceOptionsAndBlocksStaffMutations() {
		assertThatThrownBy(() -> service.createFromPreset("staff-token", staffId, businessId, "SPA", null))
				.isInstanceOf(ApiException.class)
				.satisfies(ex -> assertThat(((ApiException) ex).getStatus()).isEqualTo(HttpStatus.FORBIDDEN));

		// Choice question with < 2 options -> 422
		assertThatThrownBy(() -> service.createTemplate("owner-token", ownerId, businessId,
				new UpsertSurveyTemplateRequest(
						null, "Khảo sát lỗi", null, "CUSTOM", true, null, true,
						List.of(new UpsertQuestionRequest(
								1, "Chọn 1", "SINGLE_CHOICE", List.of("Chỉ 1 lựa chọn"), 1, 5, true, null, null, null)))))
				.isInstanceOf(ApiException.class)
				.satisfies(ex -> assertThat(((ApiException) ex).getStatus()).isEqualTo(HttpStatus.UNPROCESSABLE_ENTITY));

		// Condition referencing self/future question -> 422
		assertThatThrownBy(() -> service.createTemplate("owner-token", ownerId, businessId,
				new UpsertSurveyTemplateRequest(
						null, "Khảo sát điều kiện sai", null, "CUSTOM", true, null, true,
						List.of(new UpsertQuestionRequest(
								1, "Câu 1", "TEXT", List.of(), 1, 5, true, 1, "EQUALS", "abc")))))
				.isInstanceOf(ApiException.class)
				.satisfies(ex -> assertThat(((ApiException) ex).getStatus()).isEqualTo(HttpStatus.UNPROCESSABLE_ENTITY));
	}
}
