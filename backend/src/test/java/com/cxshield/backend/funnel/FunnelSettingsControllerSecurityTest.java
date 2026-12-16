package com.cxshield.backend.funnel;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.cxshield.backend.account.AccountRepository;
import com.cxshield.backend.account.AccountRepository.BusinessRow;
import com.cxshield.backend.account.AccountRepository.MembershipRow;
import com.cxshield.backend.account.AccountRepository.RoleRef;
import com.cxshield.backend.dto.ReviewKeywordDto;
import com.cxshield.backend.dto.RoutingRuleDto;
import com.cxshield.backend.service.FunnelSettingsService;

@SpringBootTest
@AutoConfigureMockMvc
class FunnelSettingsControllerSecurityTest {

	private static final UUID OUTSIDER_ID = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");
	private static final UUID CASHIER_ID = UUID.fromString("bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb");
	private static final UUID OWNER_ID = UUID.fromString("cccccccc-cccc-cccc-cccc-cccccccccccc");
	private static final UUID MANAGER_ID = UUID.fromString("dddddddd-dddd-dddd-dddd-dddddddddddd");
	private static final UUID BUSINESS_ID = UUID.fromString("11111111-1111-1111-1111-111111111111");
	private static final UUID OTHER_BUSINESS_ID = UUID.fromString("99999999-9999-9999-9999-999999999999");
	private static final UUID KEYWORD_ID = UUID.fromString("22222222-2222-2222-2222-222222222222");

	@Autowired
	private MockMvc mockMvc;

	@MockitoBean
	private AccountRepository accountRepository;

	@MockitoBean
	private FunnelSettingsService funnelSettingsService;

	@Test
	void rejectsUnauthenticatedRequests() throws Exception {
		mockMvc.perform(get("/api/v1/businesses/{businessId}/keywords", BUSINESS_ID))
				.andExpect(status().isUnauthorized());
		mockMvc.perform(put("/api/v1/businesses/{businessId}/routing-rules", BUSINESS_ID)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"satisfiedMinScore\":4,\"satisfiedMaxScore\":5,\"publicReviewEnabled\":true}"))
				.andExpect(status().isUnauthorized());
	}

	@Test
	void rejectsOutsiderForBothReadAndWrite() throws Exception {
		when(accountRepository.findActiveMemberships(any(), eq(OUTSIDER_ID)))
				.thenReturn(List.of(membership(OTHER_BUSINESS_ID, "OWNER")));

		mockMvc.perform(get("/api/v1/businesses/{businessId}/keywords", BUSINESS_ID)
				.with(jwt().jwt(t -> t.subject(OUTSIDER_ID.toString()))))
				.andExpect(status().isForbidden())
				.andExpect(jsonPath("$.code").value("FORBIDDEN"));

		mockMvc.perform(get("/api/v1/businesses/{businessId}/routing-rules", BUSINESS_ID)
				.with(jwt().jwt(t -> t.subject(OUTSIDER_ID.toString()))))
				.andExpect(status().isForbidden());

		mockMvc.perform(put("/api/v1/businesses/{businessId}/routing-rules", BUSINESS_ID)
				.with(jwt().jwt(t -> t.subject(OUTSIDER_ID.toString())))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"satisfiedMinScore\":1,\"satisfiedMaxScore\":5,\"publicReviewEnabled\":false}"))
				.andExpect(status().isForbidden());

		mockMvc.perform(post("/api/v1/businesses/{businessId}/keywords", BUSINESS_ID)
				.with(jwt().jwt(t -> t.subject(OUTSIDER_ID.toString())))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"keyword\":\"hack\"}"))
				.andExpect(status().isForbidden());

		verify(funnelSettingsService, never()).updateRoutingRule(any(), any());
		verify(funnelSettingsService, never()).addKeyword(any(), any());
	}

	@Test
	void allowsCashierToReadButRejectsWrite() throws Exception {
		when(accountRepository.findActiveMemberships(any(), eq(CASHIER_ID)))
				.thenReturn(List.of(membership(BUSINESS_ID, "CASHIER")));
		when(funnelSettingsService.getKeywords(BUSINESS_ID, null)).thenReturn(List.of());
		when(funnelSettingsService.getRoutingRule(BUSINESS_ID))
				.thenReturn(new RoutingRuleDto(UUID.randomUUID(), BUSINESS_ID, 4, 5, true, Instant.now(), Instant.now()));

		mockMvc.perform(get("/api/v1/businesses/{businessId}/keywords", BUSINESS_ID)
				.with(jwt().jwt(t -> t.subject(CASHIER_ID.toString()))))
				.andExpect(status().isOk());

		mockMvc.perform(get("/api/v1/businesses/{businessId}/routing-rules", BUSINESS_ID)
				.with(jwt().jwt(t -> t.subject(CASHIER_ID.toString()))))
				.andExpect(status().isOk());

		mockMvc.perform(put("/api/v1/businesses/{businessId}/routing-rules", BUSINESS_ID)
				.with(jwt().jwt(t -> t.subject(CASHIER_ID.toString())))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"satisfiedMinScore\":1,\"satisfiedMaxScore\":5,\"publicReviewEnabled\":false}"))
				.andExpect(status().isForbidden());

		mockMvc.perform(post("/api/v1/businesses/{businessId}/keywords", BUSINESS_ID)
				.with(jwt().jwt(t -> t.subject(CASHIER_ID.toString())))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"keyword\":\"test\"}"))
				.andExpect(status().isForbidden());

		mockMvc.perform(delete("/api/v1/businesses/{businessId}/keywords/{keywordId}", BUSINESS_ID, KEYWORD_ID)
				.with(jwt().jwt(t -> t.subject(CASHIER_ID.toString()))))
				.andExpect(status().isForbidden());

		verify(funnelSettingsService, never()).updateRoutingRule(any(), any());
	}

	@Test
	void allowsOwnerAndBranchManagerToModifyFunnelSettings() throws Exception {
		when(accountRepository.findActiveMemberships(any(), eq(OWNER_ID)))
				.thenReturn(List.of(membership(BUSINESS_ID, "OWNER")));
		when(accountRepository.findActiveMemberships(any(), eq(MANAGER_ID)))
				.thenReturn(List.of(membership(BUSINESS_ID, "BRANCH_MANAGER")));
		when(funnelSettingsService.updateRoutingRule(eq(BUSINESS_ID), any()))
				.thenReturn(new RoutingRuleDto(UUID.randomUUID(), BUSINESS_ID, 4, 5, true, Instant.now(), Instant.now()));
		when(funnelSettingsService.addKeyword(eq(BUSINESS_ID), any()))
				.thenReturn(new ReviewKeywordDto(KEYWORD_ID, BUSINESS_ID, "F&B", "Ngon", true, Instant.now(), Instant.now()));

		mockMvc.perform(put("/api/v1/businesses/{businessId}/routing-rules", BUSINESS_ID)
				.with(jwt().jwt(t -> t.subject(OWNER_ID.toString())))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"satisfiedMinScore\":4,\"satisfiedMaxScore\":5,\"publicReviewEnabled\":true}"))
				.andExpect(status().isOk());

		mockMvc.perform(post("/api/v1/businesses/{businessId}/keywords", BUSINESS_ID)
				.with(jwt().jwt(t -> t.subject(MANAGER_ID.toString())))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"keyword\":\"Ngon\"}"))
				.andExpect(status().isOk());
	}

	private static MembershipRow membership(UUID businessId, String roleName) {
		return new MembershipRow(UUID.randomUUID(), businessId, "ACTIVE", new RoleRef(roleName),
				new BusinessRow(businessId, "Brand", "Brand", "F&B", null, null, null));
	}
}
