package com.cxshield.backend.brand;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.cxshield.backend.account.AccountRepository;
import com.cxshield.backend.account.AccountRepository.BusinessRow;
import com.cxshield.backend.account.AccountRepository.MembershipRow;
import com.cxshield.backend.account.AccountRepository.RoleRef;
import com.cxshield.backend.brand.BrandSettingsRepository.BrandSettingsRow;
import com.cxshield.backend.brand.dto.BrandDtos.BrandSettingsResponse;
import com.cxshield.backend.brand.dto.BrandDtos.UpdateBrandSettingsRequest;
import com.cxshield.backend.common.ApiException;
import com.cxshield.backend.config.CxShieldProperties;

@ExtendWith(MockitoExtension.class)
class BrandSettingsServiceTest {

	@Mock
	private AccountRepository accountRepository;

	@Mock
	private BrandSettingsRepository brandSettingsRepository;

	private CxShieldProperties properties;
	private BrandSettingsService service;

	private final UUID userId = UUID.randomUUID();
	private final UUID businessId = UUID.randomUUID();
	private final UUID otherBusinessId = UUID.randomUUID();
	private final String token = "test-jwt";

	@BeforeEach
	void setUp() {
		properties = new CxShieldProperties(
				new CxShieldProperties.Supabase("https://example.supabase.co", "pub", "brand-logos", "srv"),
				null, null, null, null, null);
		service = new BrandSettingsService(accountRepository, brandSettingsRepository, properties);
	}

	private MembershipRow membership(UUID bId, String roleName) {
		return new MembershipRow(
				UUID.randomUUID(),
				bId,
				"ACTIVE",
				new RoleRef(roleName),
				new BusinessRow(bId, "Maison", "Maison Coffee", "F&B", "0901234567", null, "#1E40AF"));
	}

	@Test
	void getBrandSettings_returnsSavedSettings() {
		when(accountRepository.findActiveMemberships(token, userId))
			.thenReturn(List.of(membership(businessId, "OWNER")));
		when(brandSettingsRepository.findByBusinessId(businessId))
			.thenReturn(Optional.of(new BrandSettingsRow(
					UUID.randomUUID(), businessId,
					"https://example.supabase.co/storage/v1/object/public/brand-logos/u1/logo.png",
					"#BE123C", "Cảm ơn quý khách!")));

		BrandSettingsResponse res = service.getBrandSettings(token, userId, businessId);

		assertThat(res.businessId()).isEqualTo(businessId);
		assertThat(res.primaryColor()).isEqualTo("#BE123C");
		assertThat(res.thankYouMessage()).isEqualTo("Cảm ơn quý khách!");
		assertThat(res.logoUrl()).contains("brand-logos/u1/logo.png");
	}

	@Test
	void getBrandSettings_fallsBackToDefaultsWhenUnconfigured() {
		when(accountRepository.findActiveMemberships(token, userId))
			.thenReturn(List.of(membership(businessId, "STAFF")));
		when(brandSettingsRepository.findByBusinessId(businessId)).thenReturn(Optional.empty());

		BrandSettingsResponse res = service.getBrandSettings(token, userId, businessId);

		assertThat(res.businessId()).isEqualTo(businessId);
		assertThat(res.primaryColor()).isEqualTo("#1E40AF");
		assertThat(res.logoUrl()).isNull();
		assertThat(res.thankYouMessage()).isNull();
	}

	@Test
	void getBrandSettings_rejectsCrossBusinessAccess() {
		when(accountRepository.findActiveMemberships(token, userId))
			.thenReturn(List.of(membership(businessId, "OWNER")));

		assertThatThrownBy(() -> service.getBrandSettings(token, userId, otherBusinessId))
			.isInstanceOf(ApiException.class)
			.hasMessageContaining("Không tìm thấy cơ sở");
	}

	@Test
	void updateBrandSettings_forbidsStaffRole() {
		when(accountRepository.findActiveMemberships(token, userId))
			.thenReturn(List.of(membership(businessId, "STAFF")));

		UpdateBrandSettingsRequest req = new UpdateBrandSettingsRequest(null, "#1E40AF", "Thanks");
		assertThatThrownBy(() -> service.updateBrandSettings(token, userId, businessId, req))
			.isInstanceOf(ApiException.class)
			.hasMessageContaining("Chủ cơ sở hoặc Quản lý");
	}

	@Test
	void updateBrandSettings_rejectsInvalidLogoUrl() {
		when(accountRepository.findActiveMemberships(token, userId))
			.thenReturn(List.of(membership(businessId, "OWNER")));

		UpdateBrandSettingsRequest req = new UpdateBrandSettingsRequest(
				"https://evil.com/logo.png", "#1E40AF", "Thanks");
		assertThatThrownBy(() -> service.updateBrandSettings(token, userId, businessId, req))
			.isInstanceOf(ApiException.class)
			.hasMessageContaining("Logo phải được tải lên qua hệ thống");
	}

	@Test
	void updateBrandSettings_savesAndSyncsBusiness() {
		String logoUrl = "https://example.supabase.co/storage/v1/object/public/brand-logos/" + userId + "/logo.png";
		when(accountRepository.findActiveMemberships(token, userId))
			.thenReturn(List.of(membership(businessId, "BRANCH_MANAGER")));
		when(brandSettingsRepository.upsert(businessId, logoUrl, "#0F766E", "Cảm ơn bạn!"))
			.thenReturn(new BrandSettingsRow(UUID.randomUUID(), businessId, logoUrl, "#0F766E", "Cảm ơn bạn!"));

		BrandSettingsResponse res = service.updateBrandSettings(
				token, userId, businessId, new UpdateBrandSettingsRequest(logoUrl, "#0f766e", "  Cảm ơn bạn!  "));

		assertThat(res.primaryColor()).isEqualTo("#0F766E");
		assertThat(res.thankYouMessage()).isEqualTo("Cảm ơn bạn!");
		verify(accountRepository).updateBusinessProfile(eq(token), eq(businessId), any(Map.class));
	}

	@Test
	void updateBrandSettings_forbidsLegacyManagerRoleName() {
		when(accountRepository.findActiveMemberships(token, userId))
			.thenReturn(List.of(membership(businessId, "MANAGER")));

		UpdateBrandSettingsRequest req = new UpdateBrandSettingsRequest(null, "#1E40AF", "Thanks");
		assertThatThrownBy(() -> service.updateBrandSettings(token, userId, businessId, req))
			.isInstanceOf(ApiException.class)
			.hasMessageContaining("Chủ cơ sở hoặc Quản lý");
	}

}
