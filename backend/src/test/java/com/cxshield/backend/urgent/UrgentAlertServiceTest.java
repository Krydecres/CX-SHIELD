package com.cxshield.backend.urgent;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import com.cxshield.backend.account.AccountRepository;
import com.cxshield.backend.account.AccountRepository.BranchRow;
import com.cxshield.backend.account.AccountRepository.MembershipRow;
import com.cxshield.backend.account.AccountRepository.RoleRef;
import com.cxshield.backend.common.ApiException;
import com.cxshield.backend.common.BranchAccessGuard;
import com.cxshield.backend.urgent.UrgentAlertRepository.FeedbackInfo;
import com.cxshield.backend.urgent.UrgentAlertRepository.SettingsRow;
import com.cxshield.backend.urgent.UrgentAlertService.Delivery;
import com.cxshield.backend.urgent.UrgentAlertService.UrgentSettings;

class UrgentAlertServiceTest {

	private static final String TOKEN = "t";
	private static final Instant NOW = Instant.parse("2026-12-17T03:00:00Z");
	private final UUID userId = UUID.randomUUID();
	private final UUID businessId = UUID.randomUUID();
	private final UUID branchId = UUID.randomUUID();
	private final UUID feedbackId = UUID.randomUUID();

	private AccountRepository accounts;
	private UrgentAlertRepository repository;
	private UrgentMessenger messenger;
	private UrgentAlertService service;

	@BeforeEach
	void setUp() {
		accounts = mock(AccountRepository.class);
		repository = mock(UrgentAlertRepository.class);
		messenger = mock(UrgentMessenger.class);
		service = new UrgentAlertService(new BranchAccessGuard(accounts), repository, messenger,
				Clock.fixed(NOW, ZoneOffset.UTC));
		role("OWNER");
		when(accounts.findBranches(TOKEN, businessId)).thenReturn(
				List.of(new BranchRow(branchId, businessId, "CN01", "Q1", null, null, "ACTIVE", null)));
		when(repository.isEnabled()).thenReturn(true);
		when(repository.findFeedback(feedbackId)).thenReturn(Optional.of(new FeedbackInfo(feedbackId, businessId,
				branchId, "Quận 1", "0912345678", "Đồ ăn nguội, chờ 40 phút", true, 1, "B05", NOW)));
	}

	private void role(String role) {
		when(accounts.findActiveMemberships(TOKEN, userId))
			.thenReturn(List.of(new MembershipRow(UUID.randomUUID(), businessId, "ACTIVE", new RoleRef(role), null)));
	}

	private void settings(boolean sms, boolean call, boolean onUrgent, boolean onCrisis) {
		when(repository.findSettings(branchId)).thenReturn(Optional.of(
				new SettingsRow(branchId, true, List.of("0901111222", "0903333444"), sms, call, onUrgent, onCrisis)));
	}

	@Test
	void urgentCallbackSendsFlashSmsAndCallToEveryPhone() {
		settings(true, true, true, true);

		service.trigger(feedbackId, true, false);

		ArgumentCaptor<String> sms = ArgumentCaptor.forClass(String.class);
		verify(messenger).sendFlashSms(eq("0901111222"), sms.capture());
		verify(messenger).sendFlashSms(eq("0903333444"), anyString());
		verify(messenger, times(2)).call(anyString(), anyString());
		assertThat(sms.getValue()).startsWith("[KHẨN] Khách yêu cầu gọi lại tại Quận 1, bàn B05, 1 sao")
			.contains("SĐT khách: 0912345678");
		@SuppressWarnings("unchecked")
		ArgumentCaptor<Map<String, Object>> rows = ArgumentCaptor.forClass(Map.class);
		verify(repository, times(4)).insertNotification(rows.capture());
		assertThat(rows.getAllValues().get(0)).containsEntry("type", "URGENT_SMS_FLASH").containsEntry("status", "SENT")
			.containsEntry("recipient", "090****222").containsEntry("feedback_id", feedbackId);
	}

	@Test
	void providerErrorIsRecordedAsFailed() {
		settings(true, false, true, true);
		doThrow(new UrgentMessenger.SendException("Chưa cấu hình nhà cung cấp SMS"))
			.when(messenger).sendFlashSms(anyString(), anyString());

		service.trigger(feedbackId, true, false);

		@SuppressWarnings("unchecked")
		ArgumentCaptor<Map<String, Object>> rows = ArgumentCaptor.forClass(Map.class);
		verify(repository, times(2)).insertNotification(rows.capture());
		assertThat(rows.getValue()).containsEntry("status", "FAILED")
			.containsEntry("error_message", "Chưa cấu hình nhà cung cấp SMS");
	}

	@Test
	void respectsTriggerSwitchesAndDisabledSettings() {
		settings(true, false, false, true);
		service.trigger(feedbackId, true, false);
		verify(messenger, never()).sendFlashSms(anyString(), anyString());

		service.trigger(feedbackId, false, true);
		ArgumentCaptor<String> sms = ArgumentCaptor.forClass(String.class);
		verify(messenger, times(2)).sendFlashSms(anyString(), sms.capture());
		assertThat(sms.getValue()).startsWith("[KHỦNG HOẢNG]");

		when(repository.findSettings(branchId)).thenReturn(
				Optional.of(new SettingsRow(branchId, false, List.of("0901111222"), true, true, true, true)));
		service.trigger(feedbackId, true, true);
		verify(messenger, times(2)).sendFlashSms(anyString(), anyString());
	}

	@Test
	void saveNormalizesPhonesAndValidates() {
		assertThatThrownBy(() -> service.saveSettings(TOKEN, userId, businessId, branchId,
				new UrgentSettings(true, List.of(), true, false, true, true, false, false)))
			.isInstanceOf(ApiException.class).hasMessageContaining("ít nhất một số");
		assertThatThrownBy(() -> service.saveSettings(TOKEN, userId, businessId, branchId,
				new UrgentSettings(true, List.of("0901111222"), false, false, true, true, false, false)))
			.isInstanceOf(ApiException.class).hasMessageContaining("SMS Flash");
		assertThatThrownBy(() -> service.saveSettings(TOKEN, userId, businessId, branchId,
				new UrgentSettings(true, List.of("12345"), true, false, true, true, false, false)))
			.isInstanceOf(ApiException.class).hasMessageContaining("không hợp lệ");

		service.saveSettings(TOKEN, userId, businessId, branchId,
				new UrgentSettings(true, List.of("+84 901 111 222", "0901-111-222", "84903333444"), true, true, true,
						false, false, false));

		@SuppressWarnings("unchecked")
		ArgumentCaptor<Map<String, Object>> captor = ArgumentCaptor.forClass(Map.class);
		verify(repository).saveSettings(captor.capture());
		assertThat(captor.getValue()).containsEntry("phones", List.of("0901111222", "0903333444"))
			.containsEntry("on_crisis", false);
	}

	@Test
	void staffCanListAndAcknowledgeButNotConfigure() {
		role("STAFF");

		assertThat(service.list(TOKEN, userId, businessId, branchId, true, 7)).isEmpty();
		assertThatThrownBy(() -> service.getSettings(TOKEN, userId, businessId, branchId))
			.isInstanceOf(ApiException.class).hasMessageContaining("Chỉ Chủ cơ sở");

		when(repository.feedbackInBranch(feedbackId, branchId)).thenReturn(true);
		service.acknowledge(TOKEN, userId, businessId, branchId, feedbackId, "Đã gọi khách, tặng voucher");

		@SuppressWarnings("unchecked")
		ArgumentCaptor<Map<String, Object>> captor = ArgumentCaptor.forClass(Map.class);
		verify(repository).insertNotification(captor.capture());
		assertThat(captor.getValue()).containsEntry("type", "URGENT_ACK").containsEntry("user_id", userId)
			.containsEntry("content", "Đã gọi khách, tặng voucher")
			.containsEntry("recipient", userId.toString())
			.containsEntry("status", "DELIVERED");
		assertThat(captor.getValue().get("read_at")).isInstanceOf(java.time.Instant.class);
	}

	@Test
	void settingsRequestWithoutReadOnlyFieldsUsesDefaults() {
		UrgentAlertService.UrgentSettings onlyPhones = new UrgentAlertService.UrgentSettingsRequest(true,
				List.of("0901111222"), null, null, null, null).toSettings();
		assertThat(onlyPhones.enabled()).isTrue();
		assertThat(onlyPhones.smsFlash()).isTrue();
		assertThat(onlyPhones.voiceCall()).isFalse();
		assertThat(onlyPhones.onUrgentCallback()).isTrue();
		assertThat(onlyPhones.onCrisis()).isTrue();

		UrgentAlertService.UrgentSettings empty = new UrgentAlertService.UrgentSettingsRequest(null, null, null, null,
				null, null).toSettings();
		assertThat(empty.enabled()).isFalse();
		assertThat(empty.phones()).isEmpty();
	}

	@Test
	void acknowledgeOtherBranchFeedbackIsNotFound() {
		assertThatThrownBy(() -> service.acknowledge(TOKEN, userId, businessId, branchId, UUID.randomUUID(), null))
			.isInstanceOf(ApiException.class).hasMessageContaining("Không tìm thấy");
		verify(repository, never()).insertNotification(anyMap());
	}

	@Test
	void testSendUsesSavedPhones() {
		settings(true, false, true, true);

		List<Delivery> result = service.test(TOKEN, userId, businessId, branchId);

		assertThat(result).hasSize(2).allMatch(Delivery::sent);
		verify(repository, times(2)).insertNotification(any());
	}

	@Test
	void voiceTextMentionsTableAndBranch() {
		FeedbackInfo f = new FeedbackInfo(feedbackId, businessId, branchId, "Quận 1", null, null, true, 2, "A3", NOW);
		assertThat(UrgentAlertService.voiceText(f, false))
			.isEqualTo("Cảnh báo khẩn từ CX SHIELD. Khách bàn A3 yêu cầu gọi lại gấp tại chi nhánh Quận 1. "
					+ "Vui lòng mở ứng dụng để xử lý.");
	}

}
