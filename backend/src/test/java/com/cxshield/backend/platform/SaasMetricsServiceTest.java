package com.cxshield.backend.platform;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.oauth2.jwt.Jwt;

import com.cxshield.backend.audit.AuditLogService;
import com.cxshield.backend.common.ApiException;
import com.cxshield.backend.platform.SaasMetricsService.ChannelRequest;
import com.cxshield.backend.platform.SaasMetricsRepository.BusinessRow;
import com.cxshield.backend.platform.SaasMetricsRepository.ChannelRow;
import com.cxshield.backend.platform.SaasMetricsRepository.PaymentRow;
import com.cxshield.backend.platform.SaasMetricsRepository.PlanRow;
import com.cxshield.backend.platform.SaasMetricsRepository.SubscriptionRow;
import com.cxshield.backend.support.PlatformAdminRepository;

@ExtendWith(MockitoExtension.class)
class SaasMetricsServiceTest {

	private static final Instant NOW = Instant.parse("2026-12-09T03:00:00Z");

	@Mock
	private PlatformAdminRepository adminRepository;

	@Mock
	private AuditLogService auditLogService;

	@Mock
	private Jwt jwt;

	private SaasMetricsRepository repository;
	private SaasMetricsService service;
	private UUID planId;
	private UUID businessId;

	@BeforeEach
	void setUp() {
		repository = new SaasMetricsRepository(null, true);
		service = new SaasMetricsService(adminRepository, repository, auditLogService,
				Clock.fixed(NOW, ZoneOffset.UTC));
		planId = UUID.randomUUID();
		businessId = UUID.randomUUID();
		lenient().when(jwt.getSubject()).thenReturn(UUID.randomUUID().toString());
		lenient().when(adminRepository.isPlatformAdmin(jwt)).thenReturn(true);
		seedBusiness("Maison", "ACTIVE", "2026-12-03T00:00:00Z", null, "ACTIVE", "2026-12-31");
	}

	@Test
	void khongChoNguoiKhongPhaiPlatformAdminXemChiSo() {
		when(adminRepository.isPlatformAdmin(jwt)).thenReturn(false);

		assertThatThrownBy(() -> service.dashboard(jwt, 6)).isInstanceOf(ApiException.class)
			.hasMessageContaining("nhân sự vận hành nền tảng");
	}

	@Test
	void mrrQuyDoiNamVaThangKhongTinhThanhToanPending() {
		repository.seed(List.of(business("Maison", "ACTIVE", "2026-12-03T00:00:00Z", null)),
				List.of(subscription("ACTIVE", "2026-12-31")),
				List.of(
						payment(300000L, "MONTHLY", "PAID", "2026-12-04T01:00:00Z"),
						payment(1200000L, "YEARLY", "PAID", "2026-12-05T01:00:00Z"),
						payment(900000L, "MONTHLY", "PENDING", "2026-12-06T01:00:00Z")),
				List.of(plan()),
				List.of(channel("ONLINE")));

		var view = service.dashboard(jwt, 3);

		// 300k/tháng + 1.2 triệu/năm = 400k MRR; dòng PENDING bị bỏ qua.
		assertThat(view.summary().mrr()).isEqualTo(400000L);
		assertThat(view.summary().newBusinesses()).isEqualTo(1);
		assertThat(view.byChannel()).containsEntry("ONLINE", 400000L);
		assertThat(view.byPlan()).containsEntry("Cơ bản", 400000L);
		assertThat(view.rows()).allSatisfy(row -> assertThat(row.channelLabel()).isNotBlank());
	}

	@Test
	void chiaChiSoTheoGoiVaKenhBan() {
		UUID otherBusiness = UUID.randomUUID();
		repository.seed(
				List.of(
						business("Maison", "ACTIVE", "2026-12-03T00:00:00Z", null),
						new BusinessRow(otherBusiness, "Krydecres", "Krydecres", "Bán lẻ", "ACTIVE",
								OffsetDateTime.parse("2026-12-04T00:00:00Z"), null, null)),
				List.of(subscription("ACTIVE", "2026-12-31")),
				List.of(
						payment(300000L, "MONTHLY", "PAID", "2026-12-04T01:00:00Z"),
						new PaymentRow(UUID.randomUUID(), otherBusiness, null, 200000L, "PAID", "MONTHLY",
								OffsetDateTime.parse("2026-12-05T01:00:00Z"),
								OffsetDateTime.parse("2026-12-05T01:00:00Z"))),
				List.of(plan()),
				List.of(channel("ONLINE"), new ChannelRow(otherBusiness, "PARTNER", null, null)));

		var view = service.dashboard(jwt, 3);

		assertThat(view.byChannel()).containsEntry("ONLINE", 300000L).containsEntry("PARTNER", 200000L);
		assertThat(view.rows()).anySatisfy(row -> {
			assertThat(row.channel()).isEqualTo("PARTNER");
			assertThat(row.plan()).isEqualTo("CHUA_CO_GOI");
		});
	}

	@Test
	void demChurnKhiThuBaoHetHanHoacBiTamKhoa() {
		repository.seed(
				List.of(business("Maison", "ACTIVE", "2026-10-01T00:00:00Z", null)),
				List.of(subscription("CANCELLED", "2026-12-04")),
				List.of(), List.of(plan()), List.of(channel("DIRECT")));

		var view = service.dashboard(jwt, 3);

		assertThat(view.summary().churned()).isEqualTo(1);
		assertThat(view.summary().churnRate()).isGreaterThan(0);
	}

	@Test
	void ganKenhBanCapNhatBreakdownVaGhiAudit() {
		var saved = service.assignChannel(jwt, businessId, new ChannelRequest("partner", "Đối tác chiến lược"));

		assertThat(saved.channel()).isEqualTo("PARTNER");
		assertThat(saved.channelLabel()).isEqualTo("Đối tác");
		assertThat(saved.note()).isEqualTo("Đối tác chiến lược");
		assertThat(service.channels(jwt)).anySatisfy(row -> {
			assertThat(row.businessId()).isEqualTo(businessId);
			assertThat(row.channel()).isEqualTo("PARTNER");
		});
		assertThat(service.dashboard(jwt, 3).byChannel()).containsKey("PARTNER");
		verify(auditLogService).record(any(), any(), any(), any(), any(), any(), any(), any(), any(), any());
	}

	@Test
	void SCRUM626_ganTuOnlineSangPartner_ghiBeforeLaOnlineChuKhongPhaiPartner() {
		repository.seed(List.of(business("Maison", "ACTIVE", "2026-12-03T00:00:00Z", null)),
				List.of(), List.of(), List.of(), List.of(channel("ONLINE")));

		service.assignChannel(jwt, businessId, new ChannelRequest("PARTNER", null));

		var before = mapCaptor();
		var after = mapCaptor();
		verify(auditLogService).record(any(), any(), any(), any(), any(), any(), any(), before.capture(),
				after.capture(), any());
		assertThat(before.getValue()).containsEntry("channel", "ONLINE");
		assertThat(after.getValue()).containsEntry("channel", "PARTNER");
	}

	@Test
	void SCRUM626_ganKenhKhongDoi_vanGhiBeforeDungKenhCu() {
		repository.seed(List.of(business("Maison", "ACTIVE", "2026-12-03T00:00:00Z", null)),
				List.of(), List.of(), List.of(), List.of(channel("ONLINE")));

		service.assignChannel(jwt, businessId, new ChannelRequest("ONLINE", null));

		var before = mapCaptor();
		verify(auditLogService).record(any(), any(), any(), any(), any(), any(), any(), before.capture(), any(),
				any());
		assertThat(before.getValue()).containsEntry("channel", "ONLINE");
	}

	@Test
	void SCRUM626_chuaCoKenh_ghiBeforeLaDirectMacDinh() {
		service.assignChannel(jwt, businessId, new ChannelRequest("ONLINE", null));

		var before = mapCaptor();
		verify(auditLogService).record(any(), any(), any(), any(), any(), any(), any(), before.capture(), any(),
				any());
		assertThat(before.getValue()).containsEntry("channel", "DIRECT");
	}

	@SuppressWarnings("unchecked")
	private static ArgumentCaptor<Map<String, Object>> mapCaptor() {
		return ArgumentCaptor.forClass((Class<Map<String, Object>>) (Class<?>) Map.class);
	}

	@Test
	void tuChoiKenhKhongHopLeVaCoSoKhongTonTai() {
		assertThatThrownBy(() -> service.assignChannel(jwt, businessId, new ChannelRequest("ZALO", null)))
			.isInstanceOf(ApiException.class)
			.hasMessageContaining("DIRECT");
		assertThatThrownBy(() -> service.assignChannel(jwt, UUID.randomUUID(), new ChannelRequest("ONLINE", null)))
			.isInstanceOf(ApiException.class)
			.hasMessageContaining("Không tìm thấy cơ sở");
	}

	private void seedBusiness(String name, String status, String createdAt, String updatedAt,
			String subscriptionStatus, String endDate) {
		repository.seed(List.of(business(name, status, createdAt, updatedAt)),
				List.of(subscription(subscriptionStatus, endDate)), List.of(), List.of(plan()), List.of());
	}

	private BusinessRow business(String name, String status, String createdAt, String updatedAt) {
		return new BusinessRow(businessId, name, name, "F&B", status, OffsetDateTime.parse(createdAt),
				updatedAt == null ? null : OffsetDateTime.parse(updatedAt), null);
	}

	private SubscriptionRow subscription(String status, String endDate) {
		return new SubscriptionRow(UUID.randomUUID(), businessId, planId, "MONTHLY", status,
				LocalDate.parse("2026-12-01"), LocalDate.parse(endDate),
				OffsetDateTime.parse("2026-12-01T00:00:00Z"));
	}

	private PaymentRow payment(long amount, String cycle, String status, String at) {
		OffsetDateTime time = OffsetDateTime.parse(at);
		return new PaymentRow(UUID.randomUUID(), businessId, planId, amount, status, cycle,
				"PAID".equals(status) ? time : null, time);
	}

	private PlanRow plan() {
		return new PlanRow(planId, "Cơ bản", true);
	}

	private ChannelRow channel(String code) {
		return new ChannelRow(businessId, code, null, null);
	}
}
