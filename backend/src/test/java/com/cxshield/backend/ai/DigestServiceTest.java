package com.cxshield.backend.ai;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import com.cxshield.backend.account.AccountRepository;
import com.cxshield.backend.account.AccountRepository.MembershipRow;
import com.cxshield.backend.account.AccountRepository.RoleRef;
import com.cxshield.backend.ai.AiGateway.AiException;
import com.cxshield.backend.ai.DigestRepository.BranchLine;
import com.cxshield.backend.ai.DigestRepository.ReportRow;
import com.cxshield.backend.ai.DigestRepository.SettingsRow;
import com.cxshield.backend.ai.DigestRepository.TopicLine;
import com.cxshield.backend.ai.DigestRepository.Totals;
import com.cxshield.backend.ai.DigestService.DigestAnalysis;
import com.cxshield.backend.ai.DigestService.DigestSettings;
import com.cxshield.backend.ai.DigestService.SendResult;
import com.cxshield.backend.alert.AlertChannelType;
import com.cxshield.backend.alert.ChannelBroadcaster;
import com.cxshield.backend.common.ApiException;
import com.cxshield.backend.common.BranchAccessGuard;

class DigestServiceTest {

	private static final String TOKEN = "t";
	// Thứ Năm 17/12/2026 10:00 giờ Việt Nam.
	private static final Instant NOW = Instant.parse("2026-12-17T03:00:00Z");
	private final UUID userId = UUID.randomUUID();
	private final UUID businessId = UUID.randomUUID();
	private final UUID branchId = UUID.randomUUID();

	private AccountRepository accounts;
	private DigestRepository repository;
	private AiGateway ai;
	private DigestMailer mailer;
	private ChannelBroadcaster broadcaster;
	private DigestService service;

	@BeforeEach
	void setUp() {
		accounts = mock(AccountRepository.class);
		repository = mock(DigestRepository.class);
		ai = mock(AiGateway.class);
		mailer = mock(DigestMailer.class);
		broadcaster = mock(ChannelBroadcaster.class);
		service = new DigestService(new BranchAccessGuard(accounts), repository, ai, mailer, broadcaster,
				Clock.fixed(NOW, ZoneOffset.ofHours(7)));
		role("OWNER");
		when(ai.configured()).thenReturn(true);
		when(ai.model()).thenReturn("claude-opus-5-5");
		when(repository.isEnabled()).thenReturn(true);
		when(repository.businessName(businessId)).thenReturn(Optional.of("Phở Demo"));
		when(repository.totals(eq(businessId), any(), any())).thenReturn(new Totals(200, 100, 80, 40, 12, 9),
				new Totals(100, 50, 30, 20, 6, 6));
		when(repository.branches(eq(businessId), any(), any()))
			.thenReturn(List.of(new BranchLine("Quận 1", 200, 100, 80)));
		when(repository.topics(eq(businessId), any(), any())).thenReturn(List.of(new TopicLine("Phục vụ chậm", 7)));
		when(ai.structured(anyString(), anyString(), eq(DigestAnalysis.class), anyLong()))
			.thenReturn(new DigestAnalysis("Tuần tốt, hài lòng tăng.", List.of("Hài lòng 80%"),
					List.of("Phục vụ chậm tăng"), List.of("Thêm người ca tối")));
		when(repository.insertReport(anyMap())).thenAnswer(inv -> {
			Map<String, Object> c = inv.getArgument(0);
			@SuppressWarnings("unchecked")
			Map<String, Object> d = (Map<String, Object>) c.get("details");
			return Optional.of(new ReportRow(UUID.randomUUID(), "DIGEST", (String) c.get("period"),
					(String) c.get("summary"), d, (String) c.get("confidence"), null, NOW));
		});
		when(repository.ownerEmails(businessId)).thenReturn(List.of("owner@example.com"));
		when(repository.branchIds(businessId)).thenReturn(List.of(branchId));
	}

	private void role(String role) {
		when(accounts.findActiveMemberships(TOKEN, userId))
			.thenReturn(List.of(new MembershipRow(UUID.randomUUID(), businessId, "ACTIVE", new RoleRef(role), null)));
	}

	private SettingsRow settings(String frequency, String dayTime, List<String> channels, String lastPeriod) {
		return new SettingsRow(businessId, true, frequency, dayTime, channels, DigestService.SECTIONS,
				List.of("ql@example.com"), lastPeriod, null);
	}

	@Test
	void generateBuildsWeeklyDigestFromFactsAndAiSummary() {
		SendResult result = service.generateNow(TOKEN, userId, businessId, false);

		assertThat(result.digest().period()).isEqualTo("2026-W50");
		assertThat(result.digest().summary()).isEqualTo("Tuần tốt, hài lòng tăng.");
		assertThat(result.digest().text()).contains("Bản tin tuần 07/12/2026 – 13/12/2026 – Phở Demo")
			.contains("Lượt quét QR: 200 (▲100% so với kỳ trước)")
			.contains("Hài lòng 4–5 sao: 80% trên 100 lượt đánh giá")
			.contains("Phục vụ chậm: 7")
			.contains("ĐỀ XUẤT\n• Thêm người ca tối");
		ArgumentCaptor<String> facts = ArgumentCaptor.forClass(String.class);
		verify(ai).structured(anyString(), facts.capture(), eq(DigestAnalysis.class), anyLong());
		assertThat(facts.getValue()).contains("hài lòng 4–5 sao: 80% (kỳ trước 60%)").contains("- Quận 1");
		assertThat(result.deliveries()).isEmpty();
	}

	@Test
	void sendDeliversEmailToOwnersAndExtrasPlusTelegram() {
		when(repository.findSettings(businessId))
			.thenReturn(Optional.of(settings("WEEKLY", "MON 08:00", List.of("EMAIL", "TELEGRAM"), null)));
		when(broadcaster.broadcast(eq(branchId), eq(java.util.Set.of(AlertChannelType.TELEGRAM)), eq("AI_DIGEST"),
				anyString(), anyString(), anyInt()))
			.thenReturn(List.of(new ChannelBroadcaster.Delivery(AlertChannelType.TELEGRAM, "Nhóm ***", true, null)));

		SendResult result = service.generateNow(TOKEN, userId, businessId, true);

		ArgumentCaptor<List<String>> to = ArgumentCaptor.forClass(List.class);
		verify(mailer).send(to.capture(), anyString(), anyString());
		assertThat(to.getValue()).containsExactly("owner@example.com", "ql@example.com");
		assertThat(result.deliveries()).extracting(DigestService.Delivery::channel)
			.containsExactly("EMAIL", "EMAIL", "TELEGRAM");
		assertThat(result.deliveries().get(0).recipient()).isEqualTo("o***@example.com");
		verify(repository).markReportSent(result.digest().id(), NOW);
	}

	@Test
	void emailFailureIsReportedAndNotMarkedSent() {
		when(repository.findSettings(businessId))
			.thenReturn(Optional.of(settings("WEEKLY", "MON 08:00", List.of("EMAIL", "ZALO"), null)));
		doThrow(new IllegalStateException("Hệ thống chưa cấu hình máy chủ gửi email (MAIL_HOST / MAIL_FROM)."))
			.when(mailer).send(anyList(), anyString(), anyString());
		when(broadcaster.broadcast(any(), any(), anyString(), anyString(), anyString(), anyInt())).thenReturn(List.of());

		SendResult result = service.generateNow(TOKEN, userId, businessId, true);

		assertThat(result.deliveries()).allMatch(d -> !d.sent());
		assertThat(result.deliveries().get(0).error()).contains("MAIL_HOST");
		assertThat(result.deliveries().get(1).error()).contains("Kênh cảnh báo");
		verify(repository, never()).markReportSent(any(), any());
	}

	@Test
	void missingAiKeyGives503AndStoresNothing() {
		when(ai.structured(anyString(), anyString(), any(), anyLong()))
			.thenThrow(new AiException("AI_NOT_CONFIGURED", "Chưa cấu hình khoá AI (ANTHROPIC_API_KEY)"));

		assertThatThrownBy(() -> service.generateNow(TOKEN, userId, businessId, false))
			.isInstanceOf(ApiException.class).hasMessageContaining("ANTHROPIC_API_KEY");
		verify(repository, never()).insertReport(anyMap());
	}

	@Test
	void onlyOwnerCanConfigure() {
		role("BRANCH_MANAGER");

		assertThatThrownBy(() -> service.getSettings(TOKEN, userId, businessId))
			.isInstanceOf(ApiException.class).hasMessageContaining("Chủ cơ sở");
	}

	@Test
	void saveValidatesAndNormalizes() {
		assertThatThrownBy(() -> service.saveSettings(TOKEN, userId, businessId, new DigestSettings(true, "DAILY",
				null, List.of("EMAIL"), null, null, null, null, false, false)))
			.isInstanceOf(ApiException.class).hasMessageContaining("Tần suất");
		assertThatThrownBy(() -> service.saveSettings(TOKEN, userId, businessId, new DigestSettings(true, "WEEKLY",
				"MON 08:00", List.of(), null, null, null, null, false, false)))
			.isInstanceOf(ApiException.class).hasMessageContaining("ít nhất một kênh");
		assertThatThrownBy(() -> service.saveSettings(TOKEN, userId, businessId, new DigestSettings(true, "MONTHLY",
				"31 08:00", List.of("EMAIL"), null, null, null, null, false, false)))
			.isInstanceOf(ApiException.class).hasMessageContaining("1 đến 28");
		assertThatThrownBy(() -> service.saveSettings(TOKEN, userId, businessId, new DigestSettings(true, "WEEKLY",
				"fri 7:30", List.of("EMAIL"), null, List.of("sai-email"), null, null, false, false)))
			.isInstanceOf(ApiException.class).hasMessageContaining("Email không hợp lệ");

		service.saveSettings(TOKEN, userId, businessId, new DigestSettings(true, "weekly", "fri 7:30",
				List.of("email", "telegram"), List.of(), List.of(" a@b.vn ", "a@b.vn"), null, null, false, false));

		@SuppressWarnings("unchecked")
		ArgumentCaptor<Map<String, Object>> c = ArgumentCaptor.forClass(Map.class);
		verify(repository).saveSettings(c.capture());
		assertThat(c.getValue()).containsEntry("frequency", "WEEKLY").containsEntry("send_day_time", "FRI 07:30")
			.containsEntry("channels", List.of("EMAIL", "TELEGRAM")).containsEntry("extra_recipients", List.of("a@b.vn"))
			.containsEntry("sections", DigestService.SECTIONS);
	}

	@Test
	void dueRulesForWeeklyAndMonthly() {
		LocalDateTime thu10 = LocalDateTime.of(2026, 12, 17, 10, 0);
		assertThat(DigestService.isDue(settings("WEEKLY", "MON 08:00", List.of("EMAIL"), null), thu10)).isTrue();
		assertThat(DigestService.isDue(settings("WEEKLY", "MON 08:00", List.of("EMAIL"), "2026-W50"), thu10)).isFalse();
		assertThat(DigestService.isDue(settings("WEEKLY", "FRI 08:00", List.of("EMAIL"), null), thu10)).isFalse();
		assertThat(DigestService.isDue(settings("WEEKLY", "THU 11:00", List.of("EMAIL"), null), thu10)).isFalse();
		assertThat(DigestService.isDue(settings("MONTHLY", "1 08:00", List.of("EMAIL"), null), thu10)).isTrue();
		assertThat(DigestService.isDue(settings("MONTHLY", "1 08:00", List.of("EMAIL"), "2026-11"), thu10)).isFalse();
		assertThat(DigestService.isDue(settings("MONTHLY", "20 08:00", List.of("EMAIL"), null), thu10)).isFalse();
	}

	@Test
	void runDueGeneratesSendsAndRecordsPeriod() {
		when(repository.findEnabledSettings()).thenReturn(List.of(settings("MONTHLY", "1 08:00", List.of("EMAIL"), null)));

		assertThat(service.runDue()).isEqualTo(1);

		verify(mailer).send(anyList(), eq("Bản tin tháng 11/2026 – CX-SHIELD"), anyString());
		verify(repository).markSent(businessId, "2026-11", null);
	}

	@Test
	void runDueSkipsWithoutAiKey() {
		when(ai.configured()).thenReturn(false);

		assertThat(service.runDue()).isZero();
		verify(repository, never()).findEnabledSettings();
	}

	@Test
	void previousPeriodLabels() {
		assertThat(DigestService.previousPeriod("WEEKLY", LocalDate.of(2027, 1, 4)).label()).isEqualTo("2026-W53");
		assertThat(DigestService.previousPeriod("MONTHLY", LocalDate.of(2027, 1, 4)).label()).isEqualTo("2026-12");
		assertThat(DigestService.rate(1, 3)).isEqualTo("33,3%");
		assertThat(DigestService.delta(5, 10)).isEqualTo(" (▼50% so với kỳ trước)");
	}

}
