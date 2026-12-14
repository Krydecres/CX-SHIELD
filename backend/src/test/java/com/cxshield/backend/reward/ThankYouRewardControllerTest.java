package com.cxshield.backend.reward;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.OffsetDateTime;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.cxshield.backend.reward.dto.RewardDtos.ClaimRewardResponse;

@SpringBootTest
@AutoConfigureMockMvc
class ThankYouRewardControllerTest {

	private static final UUID BUSINESS_ID = UUID.fromString("11111111-1111-1111-1111-111111111111");

	@Autowired
	private MockMvc mockMvc;

	@MockitoBean
	private ThankYouRewardService service;

	@Test
	void allowsPublicClaimAndReturnsCreated() throws Exception {
		when(service.claimReward(any())).thenReturn(new ClaimRewardResponse(UUID.randomUUID(), UUID.randomUUID(),
				"CX-ABC123", UUID.randomUUID(), "ZALO", "PENDING", true, OffsetDateTime.now(), null, "msg",
				"Đã cấp mã ưu đãi."));

		mockMvc.perform(post("/api/v1/public/rewards/claim")
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"businessId\":\"" + BUSINESS_ID + "\",\"phone\":\"0901234567\",\"channel\":\"ZALO\"}"))
			.andExpect(status().isCreated())
			.andExpect(jsonPath("$.voucherCode").value("CX-ABC123"))
			.andExpect(jsonPath("$.simulated").value(true));
	}

	@Test
	void rejectsInvalidPhoneOrChannel() throws Exception {
		mockMvc.perform(post("/api/v1/public/rewards/claim")
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"businessId\":\"" + BUSINESS_ID + "\",\"phone\":\"123\",\"channel\":\"ZALO\"}"))
			.andExpect(status().isBadRequest());

		mockMvc.perform(post("/api/v1/public/rewards/claim")
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"businessId\":\"" + BUSINESS_ID + "\",\"phone\":\"0901234567\",\"channel\":\"EMAIL\"}"))
			.andExpect(status().isBadRequest());

		verify(service, never()).claimReward(any());
	}

}
