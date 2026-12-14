package com.cxshield.backend.platform;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.atLeast;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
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
import com.cxshield.backend.platform.SupportAccessRepository.GrantRow;
import com.cxshield.backend.platform.SupportAccessService.GrantRequest;
import com.cxshield.backend.platform.TenantAdminRepository.BusinessRow;
import com.cxshield.backend.support.PlatformAdminRepository;

@ExtendWith(MockitoExtension.class)
class SupportAccessServiceTest {

	@Mock
	private PlatformAdminRepository adminRepository;

	@Mock
	private AuditLogService auditLogService;

	@Mock
	private Jwt jwt;

	private SupportAccessRepository repository;
	private TenantAdminRepository tenantRepository;
	private SupportAccessService service;
	private final UUID adminId = UUID.randomUUID();
	private final UUID otherAdminId = UUID.randomUUID();
	private final UUID businessId = UUID.randomUUID();
	private final Clock clock = Clock.fixed(Instant.parse("2026-12-08T03:00:00Z"), ZoneOffset.UTC);

	@BeforeEach
	void setUp() {
		repository = new SupportAccessRepository(null, true);
		tenantRepository = new TenantAdminRepository(null, true);
		service = new SupportAccessService(adminRepository, repository, tenantRepository, auditLogService, clock);
		lenient().when(jwt.getSubject()).thenReturn(adminId.toString());
		tenantRepository.seed(new BusinessRow(businessId, "Maison", "Maison Coffee", "F&B", "0901234567", "ACTIVE",
				OffsetDateTime.parse("2026-01-01T00:00:00Z")), null, null, List.of(), List.of());
	}

	@Test
	void nonPlatformAdminCannotOpenSession() {
		when(adminRepository.isPlatformAdmin(jwt)).thenReturn(false);

		assertThatThrownBy(() -> service.grant(jwt, new GrantRequest(businessId, "Kiểm tra lỗi QR", 60, null)))
			.hasMessageContaining("vận hành nền tảng");
	}

	@Test
	void grantCreatesTimeBoxedSessionWithReason() {
		when(adminRepository.isPlatformAdmin(jwt)).thenReturn(true);

		var grant = service.grant(jwt, new GrantRequest(businessId, "Tái hiện lỗi in QR", 90, null));

		assertThat(grant.state()).isEqualTo("ACTIVE");
		assertThat(grant.businessName()).isEqualTo("Maison Coffee");
		assertThat(grant.reason()).isEqualTo("Tái hiện lỗi in QR");
		assertThat(grant.expiresAt()).isEqualTo(OffsetDateTime.parse("2026-12-08T04:30:00Z"));
		verify(auditLogService).record(any(), any(), any(), any(), any(), any(), any(), any(), any(), any());
	}

	@Test
	void grantRequiresMeaningfulReason() {
		when(adminRepository.isPlatformAdmin(jwt)).thenReturn(true);

		assertThatThrownBy(() -> service.grant(jwt, new GrantRequest(businessId, "  ", 60, null)))
			.hasMessageContaining("lý do cụ thể");
	}

	@Test
	void grantRejectsDurationOutOfRange() {
		when(adminRepository.isPlatformAdmin(jwt)).thenReturn(true);

		assertThatThrownBy(() -> service.grant(jwt, new GrantRequest(businessId, "Kiểm tra lỗi QR", 600, null)))
			.hasMessageContaining("Thời hạn phiên");
	}

	@Test
	void secondGrantReusesActiveSession() {
		when(adminRepository.isPlatformAdmin(jwt)).thenReturn(true);
		var first = service.grant(jwt, new GrantRequest(businessId, "Tái hiện lỗi in QR", 60, null));

		var second = service.grant(jwt, new GrantRequest(businessId, "Vẫn đang kiểm tra", 60, null));

		assertThat(second.id()).isEqualTo(first.id());
		assertThat(service.list(jwt, null)).hasSize(1);
	}

	@Test
	void endClosesSessionAndWritesAudit() {
		when(adminRepository.isPlatformAdmin(jwt)).thenReturn(true);
		var grant = service.grant(jwt, new GrantRequest(businessId, "Tái hiện lỗi in QR", 60, null));

		var ended = service.end(jwt, grant.id());

		assertThat(ended.state()).isEqualTo("ENDED");
		assertThat(ended.endedAt()).isNotNull();
	}

	@Test
	void onlyGrantOwnerCanEndSession() {
		when(adminRepository.isPlatformAdmin(jwt)).thenReturn(true);
		GrantRow row = new GrantRow(UUID.randomUUID(), otherAdminId, businessId, null, "Người khác mở",
				OffsetDateTime.parse("2026-12-08T03:00:00Z"), OffsetDateTime.parse("2026-12-08T04:00:00Z"), null);
		repository.seed(row);

		assertThatThrownBy(() -> service.end(jwt, row.id())).hasMessageContaining("Chỉ người đã mở phiên");
	}

	@Test
	void expiredSessionIsNotActive() {
		when(adminRepository.isPlatformAdmin(jwt)).thenReturn(true);
		GrantRow row = new GrantRow(UUID.randomUUID(), adminId, businessId, null, "Phiên cũ",
				OffsetDateTime.parse("2026-12-08T01:00:00Z"), OffsetDateTime.parse("2026-12-08T02:00:00Z"), null);
		repository.seed(row);

		assertThat(service.active(jwt, businessId)).containsEntry("active", false);
		assertThat(service.list(jwt, "ACTIVE")).isEmpty();
	}

	@Test
	void activeReturnsOpenSessionDetails() {
		when(adminRepository.isPlatformAdmin(jwt)).thenReturn(true);
		var grant = service.grant(jwt, new GrantRequest(businessId, "Tái hiện lỗi in QR", 60, null));

		var active = service.active(jwt, businessId);

		assertThat(active).containsEntry("active", true).containsEntry("grantId", grant.id());
	}

	@Test
	void unknownBusinessIsNotFound() {
		when(adminRepository.isPlatformAdmin(jwt)).thenReturn(true);

		assertThatThrownBy(() -> service.grant(jwt, new GrantRequest(UUID.randomUUID(), "Kiểm tra lỗi QR", 60, null)))
			.isInstanceOf(ApiException.class)
			.hasMessageContaining("Không tìm thấy cơ sở");
	}

	@Test
	void listFiltersByState() {
		when(adminRepository.isPlatformAdmin(jwt)).thenReturn(true);
		GrantRow ended = new GrantRow(UUID.randomUUID(), adminId, businessId, null, "Phiên đã đóng",
				OffsetDateTime.parse("2026-12-08T01:00:00Z"), OffsetDateTime.parse("2026-12-08T02:00:00Z"),
				OffsetDateTime.parse("2026-12-08T01:30:00Z"));
		repository.seed(ended);

		assertThat(service.list(jwt, "ENDED")).hasSize(1);
		assertThat(service.list(jwt, "ACTIVE")).isEmpty();
	}

	@Test
	void grantWithoutBusinessIsRejectedAndNotAudited() {
		when(adminRepository.isPlatformAdmin(jwt)).thenReturn(true);

		assertThatThrownBy(() -> service.grant(jwt, new GrantRequest(null, "Kiểm tra lỗi QR", 60, null)))
			.hasMessageContaining("chọn cơ sở");
		verify(auditLogService, never()).record(any(), any(), any(), any(), any(), any(), any(), any(), any(), any());
	}

	@Test
	void enterActiveSessionReturnsBusinessAndWritesAudit() {
		when(adminRepository.isPlatformAdmin(jwt)).thenReturn(true);
		var grant = service.grant(jwt, new GrantRequest(businessId, "Kiểm tra dữ liệu cơ sở", 60, null));

		var entered = service.enter(jwt, grant.id());

		assertThat(entered).containsEntry("businessId", businessId)
			.containsEntry("businessName", "Maison Coffee")
			.containsEntry("role", SupportAccessRepository.SUPPORT_ROLE);
		verify(auditLogService, atLeast(2)).record(any(), any(), any(), any(), any(), any(), any(), any(), any(),
				any());
	}

	@Test
	void enterEndedSessionIsRejected() {
		when(adminRepository.isPlatformAdmin(jwt)).thenReturn(true);
		var grant = service.grant(jwt, new GrantRequest(businessId, "Kiểm tra dữ liệu cơ sở", 60, null));
		service.end(jwt, grant.id());

		assertThatThrownBy(() -> service.enter(jwt, grant.id())).hasMessageContaining("đã kết thúc hoặc hết hạn");
	}

	@Test
	void enterExpiredSessionIsRejected() {
		when(adminRepository.isPlatformAdmin(jwt)).thenReturn(true);
		GrantRow expired = new GrantRow(UUID.randomUUID(), adminId, businessId, null, "Phiên cũ",
				OffsetDateTime.parse("2026-12-08T01:00:00Z"), OffsetDateTime.parse("2026-12-08T02:00:00Z"), null);
		repository.seed(expired);

		assertThatThrownBy(() -> service.enter(jwt, expired.id())).hasMessageContaining("đã kết thúc hoặc hết hạn");
	}

	@Test
	void onlyGrantOwnerCanEnterSession() {
		when(adminRepository.isPlatformAdmin(jwt)).thenReturn(true);
		GrantRow row = new GrantRow(UUID.randomUUID(), otherAdminId, businessId, null, "Người khác mở",
				OffsetDateTime.parse("2026-12-08T03:00:00Z"), OffsetDateTime.parse("2026-12-08T04:00:00Z"), null);
		repository.seed(row);

		assertThatThrownBy(() -> service.enter(jwt, row.id())).hasMessageContaining("Chỉ người đã mở phiên");
	}
}
