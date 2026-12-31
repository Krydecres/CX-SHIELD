package com.cxshield.backend.brand;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.cxshield.backend.brand.dto.BrandDtos.BrandSettingsResponse;

/**
 * SCRUM-364: [E4.2] Kiểm thử tự động (qa-auto) tùy biến thương hiệu trang khảo sát D3-06 (Backend).
 * Story cha: SCRUM-132 | Task code: SCRUM-276.
 */
@SpringBootTest
@AutoConfigureMockMvc
class BrandSettingsE42AutomationTest {

	private static final UUID USER_ID = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");
	private static final UUID BUSINESS_ID = UUID.fromString("11111111-1111-1111-1111-111111111111");

	@Autowired
	private MockMvc mockMvc;

	@MockitoBean
	private BrandSettingsService service;

	@Test
	@DisplayName("TC-01: Smoke PUT + GET /brand-settings cập nhật màu chủ đạo, logo và lời cảm ơn")
	void smokeUpdateAndFetchBrandSettings() throws Exception {
		String logo = "https://example.supabase.co/storage/v1/object/public/brand-logos/u1/logo.png";
		BrandSettingsResponse saved = new BrandSettingsResponse(BUSINESS_ID, logo, "#0F766E", "Cảm ơn quý khách!");
		when(service.updateBrandSettings(eq("test-owner-jwt"), eq(USER_ID), eq(BUSINESS_ID), any())).thenReturn(saved);
		when(service.getBrandSettings(eq("test-owner-jwt"), eq(USER_ID), eq(BUSINESS_ID))).thenReturn(saved);

		mockMvc.perform(put("/api/v1/businesses/{businessId}/brand-settings", BUSINESS_ID)
				.with(jwt().jwt(j -> j.subject(USER_ID.toString()).tokenValue("test-owner-jwt")))
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{
						  "logoUrl": "%s",
						  "primaryColor": "#0f766e",
						  "thankYouMessage": "Cảm ơn quý khách!"
						}
						""".formatted(logo)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.primaryColor").value("#0F766E"))
			.andExpect(jsonPath("$.thankYouMessage").value("Cảm ơn quý khách!"));

		mockMvc.perform(get("/api/v1/businesses/{businessId}/brand-settings", BUSINESS_ID)
				.with(jwt().jwt(j -> j.subject(USER_ID.toString()).tokenValue("test-owner-jwt"))))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.logoUrl").value(logo));
	}

	@Test
	@DisplayName("TC-02: Automation chặn PUT /brand-settings sai định dạng hex (400) và không JWT (401)")
	void rejectsInvalidColorAndUnauthenticatedAccess() throws Exception {
		mockMvc.perform(put("/api/v1/businesses/{businessId}/brand-settings", BUSINESS_ID)
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"primaryColor":"#1E40AF"}
						"""))
			.andExpect(status().isUnauthorized());

		mockMvc.perform(put("/api/v1/businesses/{businessId}/brand-settings", BUSINESS_ID)
				.with(jwt().jwt(j -> j.subject(USER_ID.toString()).tokenValue("test-owner-jwt")))
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"primaryColor":"123456"}
						"""))
			.andExpect(status().isBadRequest());
	}

}
