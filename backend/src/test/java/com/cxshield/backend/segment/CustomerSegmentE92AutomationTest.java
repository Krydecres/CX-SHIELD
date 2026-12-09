package com.cxshield.backend.segment;

import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.cxshield.backend.common.ApiException;
import com.cxshield.backend.segment.dto.CustomerSegmentDtos.CustomerComplaintItemDto;
import com.cxshield.backend.segment.dto.CustomerSegmentDtos.CustomerSegmentItemDto;
import com.cxshield.backend.segment.dto.CustomerSegmentDtos.CustomerSegmentPageResponse;

/**
 * SCRUM-376: [E9.2] Kiểm thử tự động (qa-auto) danh sách khách hàng phân nhóm D4-09 (Backend).
 * Story cha: SCRUM-147 | Task code: SCRUM-280.
 */
@SpringBootTest
@AutoConfigureMockMvc
class CustomerSegmentE92AutomationTest {

	private static final UUID USER_ID = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");
	private static final UUID BRANCH_ID = UUID.fromString("11111111-1111-1111-1111-111111111111");
	private static final UUID SEGMENT_ID = UUID.fromString("22222222-2222-2222-2222-222222222222");

	@Autowired
	private MockMvc mockMvc;

	@MockitoBean
	private CustomerSegmentService segmentService;

	@Test
	@DisplayName("TC-01: Smoke GET /api/v1/customer-segments lọc theo chi nhánh, nhóm PROMOTERS và từ khóa")
	void smokeListCustomerSegmentsByBranchAndSegment() throws Exception {
		CustomerSegmentItemDto item = new CustomerSegmentItemDto(
				SEGMENT_ID, BRANCH_ID, UUID.randomUUID(), "Nguyễn Văn A", "0901234567",
				CustomerSegmentType.PROMOTERS, 5, 0, Instant.parse("2026-12-09T08:00:00Z"));
		CustomerSegmentPageResponse page = new CustomerSegmentPageResponse(List.of(item), 0, 20, 1L, 1);

		when(segmentService.listSegments(eq("test-owner-jwt"), eq(BRANCH_ID), eq(CustomerSegmentType.PROMOTERS),
				eq("0901"), eq(0), eq(20))).thenReturn(page);

		mockMvc.perform(get("/api/v1/customer-segments")
				.param("branchId", BRANCH_ID.toString())
				.param("segment", "PROMOTERS")
				.param("search", "0901")
				.with(jwt().jwt(j -> j.subject(USER_ID.toString()).tokenValue("test-owner-jwt"))))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.data.totalElements").value(1))
			.andExpect(jsonPath("$.data.items[0].customerName").value("Nguyễn Văn A"))
			.andExpect(jsonPath("$.data.items[0].segment").value("PROMOTERS"));
	}

	@Test
	@DisplayName("TC-02: Automation GET /api/v1/customer-segments/{id}/complaints trả lịch sử khiếu nại khách")
	void automationGetCustomerComplaintHistory() throws Exception {
		CustomerComplaintItemDto complaint = new CustomerComplaintItemDto(
				UUID.randomUUID(), BRANCH_ID, "Chờ món hơi lâu", "RESOLVED", 1, false,
				Instant.parse("2026-12-08T10:00:00Z"));
		when(segmentService.getComplaintHistory(eq("test-owner-jwt"), eq(SEGMENT_ID)))
			.thenReturn(List.of(complaint));

		mockMvc.perform(get("/api/v1/customer-segments/{segmentId}/complaints", SEGMENT_ID)
				.with(jwt().jwt(j -> j.subject(USER_ID.toString()).tokenValue("test-owner-jwt"))))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.data[0].commentText").value("Chờ món hơi lâu"))
			.andExpect(jsonPath("$.data[0].status").value("RESOLVED"));
	}

	@Test
	@DisplayName("TC-03: Automation chặn không JWT (401) và thiếu branchId (400 BRANCH_ID_REQUIRED)")
	void automationRejectsUnauthenticatedAndMissingBranchId() throws Exception {
		mockMvc.perform(get("/api/v1/customer-segments"))
			.andExpect(status().isUnauthorized());

		when(segmentService.listSegments(eq("test-owner-jwt"), eq(null), eq(null), eq(null), eq(0), eq(20)))
			.thenThrow(new ApiException(HttpStatus.BAD_REQUEST, "BRANCH_ID_REQUIRED", "Vui lòng chọn chi nhánh."));

		mockMvc.perform(get("/api/v1/customer-segments")
				.with(jwt().jwt(j -> j.subject(USER_ID.toString()).tokenValue("test-owner-jwt"))))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("BRANCH_ID_REQUIRED"));
	}

}
