package com.cxshield.backend.brand;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.cxshield.backend.account.AccountRepository;
import com.cxshield.backend.account.AccountRepository.BusinessRow;
import com.cxshield.backend.account.AccountRepository.MembershipRow;
import com.cxshield.backend.account.AccountRepository.RoleRef;
import com.cxshield.backend.brand.dto.BrandDtos.BrandSettingsResponse;
import com.cxshield.backend.brand.dto.BrandDtos.UpdateBrandSettingsRequest;
import com.cxshield.backend.common.ApiException;
import com.cxshield.backend.config.CxShieldProperties;

/**
 * SCRUM-362: [E4.2] Kiểm thử mã nguồn (qa-wb) tùy biến thương hiệu trang khảo sát D3-06 (Backend).
 * Story cha: SCRUM-132 | Task code: SCRUM-276.
 */
@SpringBootTest
@AutoConfigureMockMvc
class BrandSettingsE42SourceTest {

	private static final UUID USER_ID = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");
	private static final UUID BUSINESS_ID = UUID.fromString("11111111-1111-1111-1111-111111111111");

	@Autowired
	private MockMvc mockMvc;

	@MockitoBean
	private BrandSettingsService brandSettingsService;

	@Test
	@DisplayName("TC-01: Chặn GET/PUT /brand-settings khi không có JWT (HTTP 401)")
	void rejectsUnauthenticatedBrandSettingsRequests() throws Exception {
		mockMvc.perform(get("/api/v1/businesses/{businessId}/brand-settings", BUSINESS_ID))
			.andExpect(status().isUnauthorized());

		mockMvc.perform(put("/api/v1/businesses/{businessId}/brand-settings", BUSINESS_ID)
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"primaryColor":"#1E40AF"}
						"""))
			.andExpect(status().isUnauthorized());

		verify(brandSettingsService, never()).getBrandSettings(any(), any(), any());
		verify(brandSettingsService, never()).updateBrandSettings(any(), any(), any(), any());
	}

	@Test
	@DisplayName("TC-02: Cho phép GET/PUT /brand-settings với JWT hợp lệ và chặn mã màu hex sai định dạng (400)")
	void allowsAuthorizedRequestsAndRejectsInvalidHexColor() throws Exception {
		BrandSettingsResponse resp = new BrandSettingsResponse(
				BUSINESS_ID, "https://rpfuwnwanlbovozkykee.supabase.co/storage/v1/object/public/brand-logos/logo.png",
				"#2563EB", "Cảm ơn quý khách!");
		when(brandSettingsService.getBrandSettings(eq("owner-jwt"), eq(USER_ID), eq(BUSINESS_ID))).thenReturn(resp);

		mockMvc.perform(get("/api/v1/businesses/{businessId}/brand-settings", BUSINESS_ID)
				.with(jwt().jwt(j -> j.subject(USER_ID.toString()).tokenValue("owner-jwt"))))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.primaryColor").value("#2563EB"))
			.andExpect(jsonPath("$.thankYouMessage").value("Cảm ơn quý khách!"));

		mockMvc.perform(put("/api/v1/businesses/{businessId}/brand-settings", BUSINESS_ID)
				.with(jwt().jwt(j -> j.subject(USER_ID.toString()).tokenValue("owner-jwt")))
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"primaryColor":"not-a-hex"}
						"""))
			.andExpect(status().isBadRequest());
	}

	@Test
	@DisplayName("TC-03: Tái hiện lỗi sai tên role BRANCH_MANAGER bị 403 Forbidden vì ALLOWED_ROLES dùng MANAGER")
	void detectsBranchManagerRejectedDueToRoleNameMismatch() {
		AccountRepository accountRepo = mock(AccountRepository.class);
		BrandSettingsRepository brandRepo = mock(BrandSettingsRepository.class);
		CxShieldProperties props = new CxShieldProperties(
				new CxShieldProperties.Supabase("https://example.supabase.co", "pub", "brand-logos", "srv"),
				null, null, null, null, null);

		MembershipRow branchManager = new MembershipRow(
				UUID.randomUUID(), BUSINESS_ID, "ACTIVE",
				new RoleRef("BRANCH_MANAGER"),
				new BusinessRow(BUSINESS_ID, "Maison", "Maison Coffee", "F&B", "0901234567", null, "#1E40AF"));
		when(accountRepo.findActiveMemberships("bm-jwt", USER_ID)).thenReturn(List.of(branchManager));

		// Da fix SCRUM-555: BRANCH_MANAGER duoc phep cap nhat brand settings (khong con 403 Forbidden)
		when(brandRepo.upsert(eq(BUSINESS_ID), any(), eq("#2563EB"), eq("Cảm ơn!")))
			.thenReturn(new BrandSettingsRepository.BrandSettingsRow(UUID.randomUUID(), BUSINESS_ID, null, "#2563EB", "Cảm ơn!"));

		BrandSettingsService realService = new BrandSettingsService(accountRepo, brandRepo, props);
		var updated = realService.updateBrandSettings("bm-jwt", USER_ID, BUSINESS_ID,
				new UpdateBrandSettingsRequest(null, "#2563EB", "Cảm ơn!"));
		assertThat(updated.primaryColor()).isEqualTo("#2563EB");
	}

	@Test
	@DisplayName("TC-04: Chặn logoUrl không thuộc hệ thống Supabase Storage (INVALID_LOGO_URL)")
	void rejectsExternalLogoUrl() {
		AccountRepository accountRepo = mock(AccountRepository.class);
		BrandSettingsRepository brandRepo = mock(BrandSettingsRepository.class);
		CxShieldProperties props = new CxShieldProperties(
				new CxShieldProperties.Supabase("https://example.supabase.co", "pub", "brand-logos", "srv"),
				null, null, null, null, null);

		MembershipRow owner = new MembershipRow(
				UUID.randomUUID(), BUSINESS_ID, "ACTIVE",
				new RoleRef("OWNER"),
				new BusinessRow(BUSINESS_ID, "Maison", "Maison Coffee", "F&B", "0901234567", null, "#1E40AF"));
		when(accountRepo.findActiveMemberships("owner-jwt", USER_ID)).thenReturn(List.of(owner));

		BrandSettingsService realService = new BrandSettingsService(accountRepo, brandRepo, props);
		assertThatThrownBy(() -> realService.updateBrandSettings("owner-jwt", USER_ID, BUSINESS_ID,
				new UpdateBrandSettingsRequest("https://evil.com/x.png", "#2563EB", null)))
			.isInstanceOfSatisfying(ApiException.class, ex -> {
				assertThat(ex.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
				assertThat(ex.getCode()).isEqualTo("INVALID_LOGO_URL");
			});
	}

}
