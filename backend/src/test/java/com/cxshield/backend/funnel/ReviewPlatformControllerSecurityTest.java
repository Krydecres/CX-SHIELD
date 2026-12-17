package com.cxshield.backend.funnel;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.server.ResponseStatusException;

@SpringBootTest
@AutoConfigureMockMvc
class ReviewPlatformControllerSecurityTest {

	private static final UUID USER_ID = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");
	private static final UUID BRANCH_ID = UUID.fromString("22222222-2222-2222-2222-222222222222");

	@Autowired
	private MockMvc mockMvc;

	@MockitoBean
	private ReviewPlatformService reviewPlatformService;

	@Test
	void rejectsUnauthenticatedRequests() throws Exception {
		mockMvc.perform(get("/api/v1/branches/{branchId}/review-platforms", BRANCH_ID))
				.andExpect(status().isUnauthorized());

		verify(reviewPlatformService, never()).getPlatforms(any(), any());
	}

	@Test
	void mapsResponseStatusExceptionsToClean4xxJsonInsteadOf500() throws Exception {
		when(reviewPlatformService.getPlatforms(any(), eq(BRANCH_ID)))
				.thenThrow(new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy chi nhánh."));

		mockMvc.perform(get("/api/v1/branches/{branchId}/review-platforms", BRANCH_ID)
				.with(jwt().jwt(t -> t.subject(USER_ID.toString()))))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("NOT_FOUND"))
				.andExpect(jsonPath("$.message").value("Không tìm thấy chi nhánh."));

		when(reviewPlatformService.savePlatforms(any(), eq(USER_ID), eq(BRANCH_ID), any()))
				.thenThrow(new ResponseStatusException(HttpStatus.BAD_REQUEST,
						"Tổng tỷ lệ điều hướng của các kênh đang bật phải bằng 100%."));

		mockMvc.perform(put("/api/v1/branches/{branchId}/review-platforms", BRANCH_ID)
				.with(jwt().jwt(t -> t.subject(USER_ID.toString())))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"platforms\":[{\"platformName\":\"TripAdvisor\",\"reviewDirectUrl\":\"https://tripadvisor.com/1\",\"routingWeightPercent\":90,\"isActive\":true}]}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("BAD_REQUEST"))
				.andExpect(jsonPath("$.message").value("Tổng tỷ lệ điều hướng của các kênh đang bật phải bằng 100%."));

		when(reviewPlatformService.savePlatforms(any(), eq(USER_ID), eq(BRANCH_ID), any()))
				.thenThrow(new ResponseStatusException(HttpStatus.FORBIDDEN,
						"Chỉ Chủ cơ sở hoặc Quản lý chi nhánh được lưu cấu hình kênh đánh giá."));

		mockMvc.perform(put("/api/v1/branches/{branchId}/review-platforms", BRANCH_ID)
				.with(jwt().jwt(t -> t.subject(USER_ID.toString())))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"platforms\":[{\"platformName\":\"TripAdvisor\",\"reviewDirectUrl\":\"https://tripadvisor.com/1\",\"routingWeightPercent\":100,\"isActive\":true}]}"))
				.andExpect(status().isForbidden())
				.andExpect(jsonPath("$.code").value("FORBIDDEN"));
	}
}
