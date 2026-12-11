package com.cxshield.backend.platform;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.oauth2.jwt.Jwt;

import com.cxshield.backend.account.AccountRepository;
import com.cxshield.backend.audit.AuditLogService;
import com.cxshield.backend.common.ApiException;
import com.cxshield.backend.platform.FeatureFlagRepository.FlagRow;
import com.cxshield.backend.platform.FeatureFlagRepository.OverrideRow;
import com.cxshield.backend.platform.FeatureFlagService.CreateRequest;
import com.cxshield.backend.platform.FeatureFlagService.OverrideRequest;
import com.cxshield.backend.platform.TenantAdminRepository.BusinessRow;
import com.cxshield.backend.platform.TenantAdminRepository.PlanRow;
import com.cxshield.backend.platform.TenantAdminRepository.SubscriptionRow;
import com.cxshield.backend.support.PlatformAdminRepository;

@ExtendWith(MockitoExtension.class)
class FeatureFlagServiceTest {

	@Mock
	private PlatformAdminRepository adminRepository;

	@Mock
	private AccountRepository accountRepository;

	@Mock
	private AuditLogService auditLogService;

	@Mock
	private Jwt jwt;

	private FeatureFlagRepository repository;
	private TenantAdminRepository tenantRepository;
	private FeatureFlagService service;
	private final UUID adminId = UUID.randomUUID();
	private final UUID businessId = UUID.randomUUID();
	private final UUID planId = UUID.randomUUID();

	@BeforeEach
	void setUp() {
		Clock clock = Clock.fixed(Instant.parse("2026-12-08T03:00:00Z"), ZoneOffset.UTC);
		repository = new FeatureFlagRepository(null, true);
		tenantRepository = new TenantAdminRepository(null, true);
		service = new FeatureFlagService(adminRepository, repository, tenantRepository, accountRepository,
				auditLogService, clock);
		lenient().when(jwt.getSubject()).thenReturn(adminId.toString());
		tenantRepository.seed(new BusinessRow(businessId, "Maison", "Maison Coffee", "F&B", "0901234567", "ACTIVE",
				OffsetDateTime.parse("2026-01-01T00:00:00Z")),
				new SubscriptionRow(UUID.randomUUID(), businessId, planId, "MONTHLY", "ACTIVE",
						LocalDate.parse("2026-11-01"), LocalDate.parse("2026-12-31"), true, null, null,
						OffsetDateTime.parse("2026-11-01T00:00:00Z")),
				new PlanRow(planId, "Cơ bản", 3, 50, 200000L, 1920000L, null, true), List.of(), List.of());
	}

	private FlagRow seedFlag(String key, boolean defaultOn) {
		FlagRow flag = new FlagRow(UUID.randomUUID(), key, "Mô tả", defaultOn,
				OffsetDateTime.parse("2026-12-01T00:00:00Z"), OffsetDateTime.parse("2026-12-01T00:00:00Z"));
		repository.seed(flag, List.of());
		return flag;
	}

	@Test
	void nonPlatformAdminCannotListFlags() {
		when(adminRepository.isPlatformAdmin(jwt)).thenReturn(false);

		assertThatThrownBy(() -> service.list(jwt)).hasMessageContaining("vận hành nền tảng");
	}

	@Test
	void createFlagValidatesKeyFormat() {
		when(adminRepository.isPlatformAdmin(jwt)).thenReturn(true);

		assertThatThrownBy(() -> service.create(jwt, new CreateRequest("Mobile App", null, true)))
			.hasMessageContaining("Khóa cờ");
	}

	@Test
	void createFlagRejectsDuplicateKey() {
		seedFlag("mobile_app", true);
		when(adminRepository.isPlatformAdmin(jwt)).thenReturn(true);

		assertThatThrownBy(() -> service.create(jwt, new CreateRequest("mobile_app", null, true)))
			.hasMessageContaining("đã tồn tại");
	}

	@Test
	void createFlagStoresDefaults() {
		when(adminRepository.isPlatformAdmin(jwt)).thenReturn(true);

		var flag = service.create(jwt, new CreateRequest("new_checkout", "Thanh toán mới", false));

		assertThat(flag.key()).isEqualTo("new_checkout");
		assertThat(flag.defaultOn()).isFalse();
		assertThat(service.list(jwt)).hasSize(1);
	}

	@Test
	void businessOverrideWinsOverPlanAndDefault() {
		FlagRow flag = seedFlag("saas_metrics", false);
		when(adminRepository.isPlatformAdmin(jwt)).thenReturn(true);
		service.setOverride(jwt, flag.id(), new OverrideRequest(null, planId, true, "Mở cho gói Cơ bản"));
		service.setOverride(jwt, flag.id(), new OverrideRequest(businessId, null, false, "Tắt riêng Maison"));

		assertThat(service.resolveFor(businessId)).containsEntry("saas_metrics", false);
	}

	@Test
	void planOverrideAppliesWhenNoBusinessOverride() {
		FlagRow flag = seedFlag("saas_metrics", false);
		when(adminRepository.isPlatformAdmin(jwt)).thenReturn(true);
		service.setOverride(jwt, flag.id(), new OverrideRequest(null, planId, true, "Mở cho gói Cơ bản"));

		assertThat(service.resolveFor(businessId)).containsEntry("saas_metrics", true);
	}

	@Test
	void defaultAppliesWithoutAnyOverride() {
		seedFlag("mobile_app", true);
		seedFlag("saas_metrics", false);

		assertThat(service.resolveFor(businessId)).containsEntry("mobile_app", true)
			.containsEntry("saas_metrics", false);
	}

	@Test
	void overrideRequiresExactlyOneTarget() {
		FlagRow flag = seedFlag("mobile_app", true);
		when(adminRepository.isPlatformAdmin(jwt)).thenReturn(true);

		assertThatThrownBy(() -> service.setOverride(jwt, flag.id(), new OverrideRequest(null, null, true, null)))
			.hasMessageContaining("một cơ sở hoặc một gói");
		assertThatThrownBy(
				() -> service.setOverride(jwt, flag.id(), new OverrideRequest(businessId, planId, true, null)))
			.hasMessageContaining("một cơ sở hoặc một gói");
	}

	@Test
	void settingSameOverrideTwiceUpdatesInsteadOfDuplicating() {
		FlagRow flag = seedFlag("mobile_app", true);
		when(adminRepository.isPlatformAdmin(jwt)).thenReturn(true);
		service.setOverride(jwt, flag.id(), new OverrideRequest(businessId, null, false, "Tắt thử"));
		service.setOverride(jwt, flag.id(), new OverrideRequest(businessId, null, true, "Bật lại"));

		var view = service.list(jwt).getFirst();
		assertThat(view.overrides()).hasSize(1);
		assertThat(view.overrides().getFirst().enabled()).isTrue();
		verify(auditLogService, org.mockito.Mockito.times(2)).record(any(), any(), any(), any(), any(), any(), any(),
				any(), any(), any());
	}

	@Test
	void listIncludesBusinessNameForOverrides() {
		FlagRow flag = seedFlag("mobile_app", true);
		when(adminRepository.isPlatformAdmin(jwt)).thenReturn(true);
		service.setOverride(jwt, flag.id(), new OverrideRequest(businessId, null, false, null));

		var view = service.list(jwt).getFirst();

		assertThat(view.overrides()).hasSize(1);
		assertThat(view.overrides().getFirst().businessName()).isEqualTo("Maison Coffee");
	}

	@Test
	void removeOverrideDropsIt() {
		FlagRow flag = seedFlag("mobile_app", true);
		when(adminRepository.isPlatformAdmin(jwt)).thenReturn(true);
		service.setOverride(jwt, flag.id(), new OverrideRequest(businessId, null, false, null));
		var overrideId = service.list(jwt).getFirst().overrides().getFirst().id();

		service.removeOverride(jwt, overrideId);

		assertThat(service.list(jwt).getFirst().overrides()).isEmpty();
	}

	@Test
	void unknownFlagIsNotFound() {
		when(adminRepository.isPlatformAdmin(jwt)).thenReturn(true);

		assertThatThrownBy(() -> service.setOverride(jwt, UUID.randomUUID(),
				new OverrideRequest(businessId, null, true, null)))
			.isInstanceOf(ApiException.class)
			.hasMessageContaining("Không tìm thấy cờ");
	}

	@Test
	void effectiveUsesCallersBusiness() {
		seedFlag("mobile_app", true);
		when(accountRepository.findActiveMemberships("token", adminId)).thenReturn(List.of(
				new AccountRepository.MembershipRow(UUID.randomUUID(), businessId, "ACTIVE",
						new AccountRepository.RoleRef("OWNER"), null)));

		assertThat(service.effective("token", adminId)).containsEntry("mobile_app", true);
	}

	@Test
	void isEnabledIsTrueForUnknownFlag() {
		assertThat(service.isEnabled(businessId, "chua_khai_bao")).isTrue();
	}

	@Test
	void isEnabledFollowsBusinessOverride() {
		FlagRow flag = seedFlag("google_review_inbox", true);
		when(adminRepository.isPlatformAdmin(jwt)).thenReturn(true);
		service.setOverride(jwt, flag.id(), new OverrideRequest(businessId, null, false, "Tắt riêng Maison"));

		assertThat(service.isEnabled(businessId, "google_review_inbox")).isFalse();
		assertThat(service.isEnabled(UUID.randomUUID(), "google_review_inbox")).isTrue();
	}

	// SCRUM-588: mọi thay đổi cấu hình cờ đều phải để lại nhật ký.
	@Test
	void createFlagWritesPlatformAudit() {
		when(adminRepository.isPlatformAdmin(jwt)).thenReturn(true);

		var flag = service.create(jwt, new CreateRequest("new_checkout", "Thanh toán mới", true));

		verify(auditLogService).recordPlatform(eq(adminId), eq("PLATFORM_ADMIN"), eq("CREATE"), eq("FEATURE_FLAG"),
				eq(flag.id().toString()), isNull(), any(), isNull());
	}

	@Test
	void planOverrideWritesPlatformAudit() {
		FlagRow flag = seedFlag("saas_metrics", false);
		when(adminRepository.isPlatformAdmin(jwt)).thenReturn(true);

		service.setOverride(jwt, flag.id(), new OverrideRequest(null, planId, true, "Mở cho gói Cơ bản"));

		verify(auditLogService).recordPlatform(eq(adminId), eq("PLATFORM_ADMIN"), eq("UPDATE"), eq("FEATURE_FLAG"),
				eq(flag.id().toString()), isNull(), any(), eq("Mở cho gói Cơ bản"));
	}

	@Test
	void updatingDefaultValueWritesPlatformAudit() {
		FlagRow flag = seedFlag("mobile_app", true);
		when(adminRepository.isPlatformAdmin(jwt)).thenReturn(true);

		service.update(jwt, flag.id(), new FeatureFlagService.UpdateRequest(null, false));

		verify(auditLogService).recordPlatform(eq(adminId), eq("PLATFORM_ADMIN"), eq("UPDATE"), eq("FEATURE_FLAG"),
				eq(flag.id().toString()), isNull(), any(), isNull());
	}
}
