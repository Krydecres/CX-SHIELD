package com.cxshield.backend.onboarding;

import static org.hamcrest.Matchers.hasSize;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.core.MethodParameter;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.support.WebDataBinderFactory;
import org.springframework.web.context.request.NativeWebRequest;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.method.support.ModelAndViewContainer;

import com.cxshield.backend.account.AccountRepository;
import com.cxshield.backend.account.AccountRepository.BusinessRow;
import com.cxshield.backend.account.AccountRepository.MembershipRow;
import com.cxshield.backend.account.AccountRepository.RoleRef;
import com.cxshield.backend.common.GlobalExceptionHandler;
import com.cxshield.backend.onboarding.OnboardingChecklistService.ChecklistResponse;

/**
 * SCRUM-512 (E33.2 qa-auto): End-to-end controller automation tests for
 * D6-05 Onboarding Checklist endpoints.
 */
@ExtendWith(MockitoExtension.class)
class Scrum512ChecklistAutomationTest {

	@Mock
	private AccountRepository accountRepository;

	private OnboardingChecklistService service;
	private MockMvc mockMvc;

	private final UUID userId = UUID.randomUUID();
	private final UUID businessId = UUID.randomUUID();
	private final String token = "test-jwt-512";

	@BeforeEach
	void setUp() {
		service = new OnboardingChecklistService(new OnboardingChecklistRepository(null, true), accountRepository,
				Clock.fixed(Instant.parse("2026-12-10T10:00:00Z"), ZoneOffset.UTC));
		Jwt jwt = Jwt.withTokenValue(token)
			.header("alg", "none")
			.subject(userId.toString())
			.build();
		mockMvc = MockMvcBuilders.standaloneSetup(new OnboardingChecklistController(service))
			.setControllerAdvice(new GlobalExceptionHandler())
			.setCustomArgumentResolvers(new HandlerMethodArgumentResolver() {
				@Override
				public boolean supportsParameter(MethodParameter parameter) {
					return Jwt.class.isAssignableFrom(parameter.getParameterType());
				}

				@Override
				public Object resolveArgument(MethodParameter parameter, ModelAndViewContainer mavContainer,
						NativeWebRequest webRequest, WebDataBinderFactory binderFactory) {
					return jwt;
				}
			})
			.build();
	}

	private void mockOwner() {
		when(accountRepository.findActiveMemberships(token, userId)).thenReturn(List.of(new MembershipRow(
				UUID.randomUUID(), businessId, "ACTIVE", new RoleRef("OWNER"),
				new BusinessRow(businessId, "Maison", "Maison Coffee", "F&B", "0901234567", null, "#1E40AF"))));
	}

	@Test
	void tc01_getChecklist_returnsNineDefaultStepsWithInteractiveTargets() throws Exception {
		mockOwner();
		mockMvc.perform(get("/api/v1/onboarding-checklist").param("businessId", businessId.toString()))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.data.total").value(9))
			.andExpect(jsonPath("$.data.completed").value(0))
			.andExpect(jsonPath("$.data.percent").value(0))
			.andExpect(jsonPath("$.data.steps", hasSize(9)))
			.andExpect(jsonPath("$.data.steps[0].stepCode").value("place"))
			.andExpect(jsonPath("$.data.steps[0].targetPath").value("/funnel/google-place"))
			.andExpect(jsonPath("$.data.steps[0].targetLabel").value("Lưu Place ID"));
	}

	@Test
	void tc02_markCompleteSkipAndResetChecklistFlow() throws Exception {
		mockOwner();
		ChecklistResponse init = service.getChecklist(token, userId, businessId);
		UUID step1 = init.steps().get(0).id();
		UUID step2 = init.steps().get(1).id();

		mockMvc.perform(post("/api/v1/onboarding-checklist/" + step1)
			.param("businessId", businessId.toString())
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"skipped\":false}"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.data.completed").value(1))
			.andExpect(jsonPath("$.data.percent").value(11));

		mockMvc.perform(post("/api/v1/onboarding-checklist/" + step2)
			.param("businessId", businessId.toString())
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"skipped\":true}"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.data.completed").value(2))
			.andExpect(jsonPath("$.data.percent").value(22));

		mockMvc.perform(post("/api/v1/onboarding-checklist/reset")
			.param("businessId", businessId.toString()))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.data.completed").value(0))
			.andExpect(jsonPath("$.data.percent").value(0))
			.andExpect(jsonPath("$.data.finished").value(false));
	}

	@Test
	void tc03_nonMemberReceives404BusinessNotFound() throws Exception {
		when(accountRepository.findActiveMemberships(token, userId)).thenReturn(List.of());
		mockMvc.perform(get("/api/v1/onboarding-checklist").param("businessId", UUID.randomUUID().toString()))
			.andExpect(status().isNotFound())
			.andExpect(jsonPath("$.code").value("BUSINESS_NOT_FOUND"));
	}

}
