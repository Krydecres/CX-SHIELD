package com.cxshield.backend.report;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.cxshield.backend.report.dto.BranchComparisonDtos.BranchComparisonResponse;
import com.cxshield.backend.report.dto.BranchComparisonDtos.BranchMetrics;
import com.cxshield.backend.report.dto.BranchComparisonDtos.ComparisonTotals;

@SpringBootTest
@AutoConfigureMockMvc
class BranchComparisonControllerTest {

	private static final UUID BUSINESS = UUID.fromString("11111111-1111-1111-1111-111111111111");
	private static final UUID BRANCH = UUID.fromString("22222222-2222-2222-2222-222222222222");

	@Autowired
	private MockMvc mockMvc;

	@MockitoBean
	private BranchComparisonService service;

	@Test
	void requiresLogin() throws Exception {
		mockMvc.perform(get("/api/v1/businesses/{b}/branch-comparison", BUSINESS)).andExpect(status().isUnauthorized());
	}

	@Test
	void passesDateRangeAndReturnsRows() throws Exception {
		LocalDate from = LocalDate.of(2026, 12, 1);
		LocalDate to = LocalDate.of(2026, 12, 17);
		when(service.compare(any(), eq(BUSINESS), eq(from), eq(to))).thenReturn(new BranchComparisonResponse(from, to,
				new ComparisonTotals(10, 8, 6, 75.0, 4, 40.0, 2, 1, 50.0, 45.0),
				List.of(new BranchMetrics(BRANCH, "CN01", "Quận 1", 10, 8, 6, 75.0, 4, 40.0, 2, 1, 50.0, 45.0, 1))));

		mockMvc.perform(get("/api/v1/businesses/{b}/branch-comparison", BUSINESS).param("from", "2026-12-01")
				.param("to", "2026-12-17")
				.with(jwt()))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.totals.satisfactionRate").value(75.0))
			.andExpect(jsonPath("$.branches[0].branchCode").value("CN01"))
			.andExpect(jsonPath("$.branches[0].avgResolveMinutes").value(45.0))
			.andExpect(jsonPath("$.branches[0].rank").value(1));
	}

}
