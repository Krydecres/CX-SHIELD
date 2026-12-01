package com.cxshield.backend.audit;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.cxshield.backend.audit.dto.AuditDtos.AuditLogPageResponse;
import com.cxshield.backend.audit.dto.AuditDtos.AuditLogResponse;
import com.cxshield.backend.common.ApiException;

@SpringBootTest
@AutoConfigureMockMvc
class AuditLogControllerSecurityTest {

	private static final UUID USER_ID = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");
	private static final UUID BUSINESS_ID = UUID.fromString("11111111-1111-1111-1111-111111111111");

	@Autowired
	private MockMvc mockMvc;

	@MockitoBean
	private AuditLogService auditLogService;

	@Test
	void rejectsUnauthenticatedAuditLogRequests() throws Exception {
		mockMvc.perform(get("/api/v1/businesses/{businessId}/audit-logs", BUSINESS_ID))
			.andExpect(status().isUnauthorized());
		mockMvc.perform(get("/api/v1/businesses/{businessId}/audit-logs/export", BUSINESS_ID))
			.andExpect(status().isUnauthorized());

		verify(auditLogService, never()).listLogs(any(), any(), any(), any());
		verify(auditLogService, never()).exportExcel(any(), any(), any(), any());
	}

	@Test
	void listsAndExportsAuditLogsWithJwtAndMapsForbidden() throws Exception {
		when(auditLogService.listLogs(any(), eq(USER_ID), eq(BUSINESS_ID), any())).thenReturn(new AuditLogPageResponse(
				List.of(new AuditLogResponse(UUID.randomUUID(), BUSINESS_ID, USER_ID, "owner@example.com", "Owner",
						"OWNER", "CREATE", "BRANCH", "b-1", null, Map.of("name", "Q1"), null, null, null,
						OffsetDateTime.now())),
				0, 20, false));
		when(auditLogService.exportExcel(any(), eq(USER_ID), eq(BUSINESS_ID), any())).thenReturn(new byte[] { 1, 2, 3 });

		mockMvc.perform(get("/api/v1/businesses/{businessId}/audit-logs", BUSINESS_ID)
				.with(jwt().jwt(t -> t.subject(USER_ID.toString()))))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.items.length()").value(1))
			.andExpect(jsonPath("$.items[0].action").value("CREATE"));

		mockMvc.perform(get("/api/v1/businesses/{businessId}/audit-logs/export", BUSINESS_ID)
				.with(jwt().jwt(t -> t.subject(USER_ID.toString()))))
			.andExpect(status().isOk())
			.andExpect(header().string("Content-Disposition", "attachment; filename=\"audit-logs.xlsx\""));

		when(auditLogService.listLogs(any(), eq(USER_ID), eq(BUSINESS_ID), any()))
			.thenThrow(ApiException.forbidden("Chỉ Chủ cơ sở hoặc Quản lý chi nhánh được xem nhật ký thao tác."));

		mockMvc.perform(get("/api/v1/businesses/{businessId}/audit-logs", BUSINESS_ID)
				.with(jwt().jwt(t -> t.subject(USER_ID.toString()))))
			.andExpect(status().isForbidden())
			.andExpect(jsonPath("$.code").value("FORBIDDEN"));
	}

}
