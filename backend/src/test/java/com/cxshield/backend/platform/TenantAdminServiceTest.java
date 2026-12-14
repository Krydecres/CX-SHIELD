package com.cxshield.backend.platform;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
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

import com.cxshield.backend.audit.AuditLogService;
import com.cxshield.backend.common.ApiException;
import com.cxshield.backend.platform.TenantAdminRepository.BranchRow;
import com.cxshield.backend.platform.TenantAdminRepository.BusinessRow;
import com.cxshield.backend.platform.TenantAdminRepository.PlanRow;
import com.cxshield.backend.platform.TenantAdminRepository.QrRow;
import com.cxshield.backend.platform.TenantAdminRepository.SubscriptionRow;
import com.cxshield.backend.support.PlatformAdminRepository;

@ExtendWith(MockitoExtension.class)
class TenantAdminServiceTest {

	@Mock
	private PlatformAdminRepository adminRepository;

	@Mock
	private AuditLogService auditLogService;

	@Mock
	private Jwt jwt;

	private TenantAdminRepository repository;
	private TenantAdminService service;
	private final UUID adminId = UUID.randomUUID();
	private final UUID planId = UUID.randomUUID();

	@BeforeEach
	void setUp() {
		Clock clock = Clock.fixed(Instant.parse("2026-12-08T03:00:00Z"), ZoneOffset.UTC);
		repository = new TenantAdminRepository(null, true);
		service = new TenantAdminService(adminRepository, repository, auditLogService, clock);
		lenient().when(jwt.getSubject()).thenReturn(adminId.toString());
	}

	private BusinessRow seedTenant(String name, String status, LocalDate endDate, LocalDate trialEndDate,
			String subscriptionStatus) {
		UUID businessId = UUID.randomUUID();
		BusinessRow business = new BusinessRow(businessId, name, name, "F&B", "0901234567", status,
				OffsetDateTime.parse("2026-01-01T00:00:00Z"));
		SubscriptionRow subscription = new SubscriptionRow(UUID.randomUUID(), businessId, planId, "MONTHLY",
				subscriptionStatus, LocalDate.parse("2026-11-01"), endDate, true, trialEndDate, null,
				OffsetDateTime.parse("2026-11-01T00:00:00Z"));
		PlanRow plan = new PlanRow(planId, "Cơ bản", 3, 50, 200000L, 1920000L, null, true);
		UUID firstBranchId = UUID.randomUUID();
		repository.seed(business, subscription, plan,
				List.of(new BranchRow(firstBranchId, businessId, "ACTIVE"),
						new BranchRow(UUID.randomUUID(), businessId, "ACTIVE")),
				List.of(new QrRow(UUID.randomUUID(), firstBranchId)));
		return business;
	}

	private BusinessRow seedTenant(String name) {
		return seedTenant(name, "ACTIVE", LocalDate.parse("2026-12-31"), null, "ACTIVE");
	}

	@Test
	void nonPlatformAdminCannotListTenants() {
		when(adminRepository.isPlatformAdmin(jwt)).thenReturn(false);

		assertThatThrownBy(() -> service.list(jwt, null, null)).hasMessageContaining("vận hành nền tảng");
	}

	@Test
	void listShowsPlanLimitsAndUsage() {
		seedTenant("Maison Coffee");
		when(adminRepository.isPlatformAdmin(jwt)).thenReturn(true);

		var tenants = service.list(jwt, null, null);

		assertThat(tenants).hasSize(1);
		var tenant = tenants.getFirst();
		assertThat(tenant.name()).isEqualTo("Maison Coffee");
		assertThat(tenant.planName()).isEqualTo("Cơ bản");
		assertThat(tenant.branchLimit()).isEqualTo(3);
		assertThat(tenant.branchUsed()).isEqualTo(2);
		assertThat(tenant.qrLimit()).isEqualTo(50);
		assertThat(tenant.qrUsed()).isEqualTo(1);
		assertThat(tenant.daysRemaining()).isEqualTo(23);
		assertThat(tenant.state()).isEqualTo("ACTIVE");
	}

	@Test
	void expiringSoonWhenEndDateWithinSevenDays() {
		seedTenant("Sắp hết hạn", "ACTIVE", LocalDate.parse("2026-12-12"), null, "ACTIVE");
		when(adminRepository.isPlatformAdmin(jwt)).thenReturn(true);

		var tenant = service.list(jwt, null, null).getFirst();

		assertThat(tenant.expiringSoon()).isTrue();
		assertThat(tenant.state()).isEqualTo("EXPIRING_SOON");
	}

	@Test
	void expiredWhenEndDatePassed() {
		seedTenant("Quá hạn", "ACTIVE", LocalDate.parse("2026-12-01"), null, "ACTIVE");
		when(adminRepository.isPlatformAdmin(jwt)).thenReturn(true);

		var tenant = service.list(jwt, null, null).getFirst();

		assertThat(tenant.overdue()).isTrue();
		assertThat(tenant.state()).isEqualTo("EXPIRED");
		assertThat(tenant.daysRemaining()).isEqualTo(-7);
	}

	@Test
	void trialStateWhileTrialEndDateInFuture() {
		seedTenant("Dùng thử", "ACTIVE", LocalDate.parse("2026-12-31"), LocalDate.parse("2026-12-15"), "TRIAL");
		when(adminRepository.isPlatformAdmin(jwt)).thenReturn(true);

		var tenant = service.list(jwt, null, null).getFirst();

		assertThat(tenant.trial()).isTrue();
		assertThat(tenant.trialDaysRemaining()).isEqualTo(7);
		assertThat(tenant.state()).isEqualTo("TRIAL");
	}

	@Test
	void filterByStateAndKeyword() {
		seedTenant("Maison Coffee");
		seedTenant("Bakery Chain", "ACTIVE", LocalDate.parse("2026-12-01"), null, "ACTIVE");
		when(adminRepository.isPlatformAdmin(jwt)).thenReturn(true);

		assertThat(service.list(jwt, "EXPIRED", null)).hasSize(1);
		assertThat(service.list(jwt, null, "bakery")).hasSize(1);
		assertThat(service.list(jwt, null, "khong-co")).isEmpty();
	}

	@Test
	void extendFromTodayWhenSubscriptionAlreadyExpired() {
		BusinessRow business = seedTenant("Quá hạn", "ACTIVE", LocalDate.parse("2026-12-01"), null, "ACTIVE");
		when(adminRepository.isPlatformAdmin(jwt)).thenReturn(true);

		var tenant = service.extend(jwt, business.id(), 30, "Khách đã chuyển khoản");

		assertThat(tenant.endDate()).isEqualTo(LocalDate.parse("2027-01-07"));
		assertThat(tenant.state()).isEqualTo("ACTIVE");
		verify(auditLogService).record(any(), any(), any(), any(), any(), any(), any(), any(), any(), any());
	}

	@Test
	void extendFromCurrentEndWhenStillActive() {
		BusinessRow business = seedTenant("Maison Coffee");
		when(adminRepository.isPlatformAdmin(jwt)).thenReturn(true);

		var tenant = service.extend(jwt, business.id(), 30, null);

		assertThat(tenant.endDate()).isEqualTo(LocalDate.parse("2027-01-30"));
	}

	@Test
	void extendRejectsInvalidDays() {
		BusinessRow business = seedTenant("Maison Coffee");
		when(adminRepository.isPlatformAdmin(jwt)).thenReturn(true);

		assertThatThrownBy(() -> service.extend(jwt, business.id(), 0, null))
			.hasMessageContaining("Số ngày gia hạn");
	}

	@Test
	void suspendAndReactivateToggleBusinessStatus() {
		BusinessRow business = seedTenant("Maison Coffee");
		when(adminRepository.isPlatformAdmin(jwt)).thenReturn(true);

		var suspended = service.suspend(jwt, business.id(), "Vi phạm điều khoản");
		assertThat(suspended.state()).isEqualTo("SUSPENDED");
		assertThat(suspended.businessStatus()).isEqualTo("SUSPENDED");

		var reactivated = service.reactivate(jwt, business.id(), "Đã khắc phục");
		assertThat(reactivated.state()).isEqualTo("ACTIVE");
		verify(auditLogService, times(2)).record(any(), any(), any(), any(), any(), any(), any(), any(), any(), any());
	}

	@Test
	void suspendTwiceIsConflict() {
		BusinessRow business = seedTenant("Maison Coffee");
		when(adminRepository.isPlatformAdmin(jwt)).thenReturn(true);
		service.suspend(jwt, business.id(), null);

		assertThatThrownBy(() -> service.suspend(jwt, business.id(), null)).hasMessageContaining("đã bị tạm khoá");
	}

	@Test
	void reactivateActiveTenantIsConflictAndWritesNoAudit() {
		BusinessRow business = seedTenant("Maison Coffee");
		when(adminRepository.isPlatformAdmin(jwt)).thenReturn(true);

		assertThatThrownBy(() -> service.reactivate(jwt, business.id(), null)).hasMessageContaining("không bị tạm khoá");
		verify(auditLogService, never()).record(any(), any(), any(), any(), any(), any(), any(), any(), any(), any());
	}

	@Test
	void statsCountsTenantsByState() {
		seedTenant("Maison Coffee");
		seedTenant("Quá hạn", "ACTIVE", LocalDate.parse("2026-12-01"), null, "ACTIVE");
		when(adminRepository.isPlatformAdmin(jwt)).thenReturn(true);

		var stats = service.stats(jwt);

		assertThat(stats.total()).isEqualTo(2);
		assertThat(stats.byState().get("ACTIVE")).isEqualTo(1);
		assertThat(stats.byState().get("EXPIRED")).isEqualTo(1);
	}

	@Test
	void unknownTenantIsNotFound() {
		when(adminRepository.isPlatformAdmin(jwt)).thenReturn(true);

		assertThatThrownBy(() -> service.suspend(jwt, UUID.randomUUID(), null))
			.isInstanceOf(ApiException.class)
			.hasMessageContaining("Không tìm thấy cơ sở");
	}
}
