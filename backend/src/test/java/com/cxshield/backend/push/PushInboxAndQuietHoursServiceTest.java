package com.cxshield.backend.push;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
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

import com.cxshield.backend.account.AccountRepository;
import com.cxshield.backend.account.AccountRepository.MembershipRow;
import com.cxshield.backend.account.AccountRepository.RoleRef;
import com.cxshield.backend.common.ApiException;
import com.cxshield.backend.mobile.PushDeviceRepository;
import com.cxshield.backend.mobile.PushDeviceRepository.DeviceRow;
import com.cxshield.backend.push.PushNotificationRepository.PushRow;
import com.cxshield.backend.push.PushNotificationService.InboxView;
import com.cxshield.backend.push.PushNotificationService.NotificationPreferenceView;
import com.cxshield.backend.push.PushNotificationService.PreferenceItemRequest;
import com.cxshield.backend.push.PushNotificationService.PushView;
import com.cxshield.backend.push.PushNotificationService.UpdatePreferencesRequest;

/**
 * SCRUM-493 (E35.3 / M6-03): Unit test Trung tâm thông báo In-app Inbox (lọc theo loại, ghim việc cần làm)
 * và cấu hình Giờ yên tĩnh theo từng loại thông báo.
 */
class PushInboxAndQuietHoursServiceTest {

	private static final String TOKEN = "owner-token";
	private static final UUID USER = UUID.randomUUID();
	private static final UUID OTHER_USER = UUID.randomUUID();
	private static final UUID BUSINESS = UUID.randomUUID();
	// 2026-12-10T16:30:00Z == 23:30 Asia/Ho_Chi_Minh (nằm trong khung giờ yên tĩnh 22:00 - 07:00)
	private static final Instant LATE_NIGHT_UTC = Instant.parse("2026-12-10T16:30:00Z");
	private static final OffsetDateTime NOW_AT = OffsetDateTime.ofInstant(LATE_NIGHT_UTC, ZoneOffset.UTC);

	private AccountRepository accountRepository;
	private PushDeviceRepository devices;
	private PushNotificationRepository repository;
	private PushSender sender;
	private PushNotificationService service;

	@BeforeEach
	void setUp() {
		accountRepository = mock(AccountRepository.class);
		devices = mock(PushDeviceRepository.class);
		repository = new PushNotificationRepository(null, true);
		repository.clear();
		sender = mock(PushSender.class);
		when(sender.isConfigured()).thenReturn(true);
		when(sender.name()).thenReturn("fcm-mock");
		service = new PushNotificationService(accountRepository, repository, devices, sender,
				Clock.fixed(LATE_NIGHT_UTC, ZoneOffset.UTC));
		when(accountRepository.findActiveMemberships(TOKEN, USER)).thenReturn(List.of(
				new MembershipRow(UUID.randomUUID(), BUSINESS, "ACTIVE", new RoleRef("OWNER"), null)));
	}

	@Test
	void inboxFiltersByCategoryAndPinnedAndSortsPinnedFirst() {
		PushRow older = repository.insert(new PushRow(UUID.randomUUID(), BUSINESS, null, USER, "COMPLAINT", "NORMAL",
				"Khiếu nại cũ", "Nội dung 1", "/complaints/1", "COMPLAINT", UUID.randomUUID(), null, null, null,
				NOW_AT.minusHours(2)));
		PushRow newer = repository.insert(new PushRow(UUID.randomUUID(), BUSINESS, null, USER, "REVIEW", "NORMAL",
				"Đánh giá mới", "Nội dung 2", "/reviews", "REVIEW", UUID.randomUUID(), null, null, null,
				NOW_AT.minusMinutes(10)));

		// Ghim thông báo cũ hơn -> phải nổi lên đầu hộp thư
		PushView pinned = service.togglePin(USER, older.id(), true);
		assertThat(pinned.pinned()).isTrue();
		assertThat(pinned.pinnedAt()).isNotNull();

		InboxView all = service.inbox(TOKEN, USER, "all", null, 30);
		assertThat(all.pinnedCount()).isEqualTo(1);
		assertThat(all.items()).extracting(PushView::id).containsExactly(older.id(), newer.id());

		InboxView onlyPinned = service.inbox(TOKEN, USER, "pinned", null, 30);
		assertThat(onlyPinned.items()).extracting(PushView::id).containsExactly(older.id());

		InboxView onlyReview = service.inbox(TOKEN, USER, "all", "REVIEW", 30);
		assertThat(onlyReview.items()).extracting(PushView::id).containsExactly(newer.id());

		// Bỏ ghim -> trở lại thứ tự mới nhất trước
		PushView unpinned = service.togglePin(USER, older.id(), false);
		assertThat(unpinned.pinned()).isFalse();
		InboxView afterUnpin = service.inbox(TOKEN, USER, "all", null, 30);
		assertThat(afterUnpin.pinnedCount()).isEqualTo(0);
		assertThat(afterUnpin.items()).extracting(PushView::id).containsExactly(newer.id(), older.id());
	}

	@Test
	void pinAndMarkUnreadBlockCrossUserAccessIdor() {
		PushRow foreign = repository.insert(new PushRow(UUID.randomUUID(), BUSINESS, null, OTHER_USER, "COMPLAINT",
				"NORMAL", "Của người khác", "Body", null, null, null, NOW_AT, null, null, NOW_AT));

		assertThatThrownBy(() -> service.togglePin(USER, foreign.id(), true))
			.isInstanceOfSatisfying(ApiException.class, ex -> assertThat(ex.getStatus().value()).isEqualTo(403));
		assertThatThrownBy(() -> service.markUnread(USER, foreign.id()))
			.isInstanceOfSatisfying(ApiException.class, ex -> assertThat(ex.getStatus().value()).isEqualTo(403));
	}

	@Test
	void markUnreadResetsReadStateAndIncrementsUnreadCount() {
		PushRow readItem = repository.insert(new PushRow(UUID.randomUUID(), BUSINESS, null, USER, "SYSTEM", "NORMAL",
				"Thông báo hệ thống", "Body", null, null, null, NOW_AT, null, null, NOW_AT));
		assertThat(service.unreadCount(TOKEN, USER)).isEqualTo(0);

		PushView unread = service.markUnread(USER, readItem.id());

		assertThat(unread.read()).isFalse();
		assertThat(unread.readAt()).isNull();
		assertThat(service.unreadCount(TOKEN, USER)).isEqualTo(1);
	}

	@Test
	void getPreferencesReturnsAllFourStandardCategoriesWithDefaults() {
		List<NotificationPreferenceView> prefs = service.getPreferences(USER);

		assertThat(prefs).extracting(NotificationPreferenceView::category)
			.containsExactly("COMPLAINT", "REVIEW", "SYSTEM", "BILLING");
		assertThat(prefs).allSatisfy(p -> {
			assertThat(p.pushEnabled()).isTrue();
			assertThat(p.quietFrom()).isNull();
			assertThat(p.quietTo()).isNull();
			assertThat(p.inQuietHoursNow()).isFalse();
		});
	}

	@Test
	void savePreferencesOvernightQuietHoursSuppressesNormalPushButAllowsUrgent() throws Exception {
		List<NotificationPreferenceView> saved = service.savePreferences(USER, new UpdatePreferencesRequest(List.of(
				new PreferenceItemRequest("COMPLAINT", true, "22:00", "07:00", 1),
				new PreferenceItemRequest("REVIEW", false, null, null, 1))));

		NotificationPreferenceView complaintPref = saved.stream()
			.filter(p -> "COMPLAINT".equals(p.category()))
			.findFirst()
			.orElseThrow();
		assertThat(complaintPref.quietFrom()).isEqualTo("22:00");
		assertThat(complaintPref.quietTo()).isEqualTo("07:00");
		// Clock là 23:30 giờ Việt Nam -> đang trong giờ yên tĩnh 22:00 - 07:00
		assertThat(complaintPref.inQuietHoursNow()).isTrue();

		when(devices.findActive(USER)).thenReturn(List.of(
				new DeviceRow(UUID.randomUUID(), USER, "ANDROID", "fcm-token-1", "Pixel", "1.0.0", NOW_AT, null)));

		// Thông báo NORMAL trong giờ yên tĩnh -> KHÔNG đẩy push
		repository.insert(new PushRow(UUID.randomUUID(), BUSINESS, null, USER, "COMPLAINT", "NORMAL",
				"Góp ý thường lúc khuya", "Body", null, null, null, null, null, null, NOW_AT));
		service.dispatchPending(10);
		verify(sender, never()).send(anyString(), any());

		// Thông báo URGENT trong giờ yên tĩnh -> VẪN đẩy xuyên giờ yên tĩnh
		repository.insert(new PushRow(UUID.randomUUID(), BUSINESS, null, USER, "COMPLAINT", "URGENT",
				"Góp ý khẩn 1 sao", "Body", null, null, null, null, null, null, NOW_AT));
		service.dispatchPending(10);
		verify(sender, times(1)).send(anyString(), any());
	}

	@Test
	void savePreferencesValidatesCategoryTimeFormatAndEqualStartEnd() {
		assertThatThrownBy(() -> service.savePreferences(USER, new UpdatePreferencesRequest(List.of(
				new PreferenceItemRequest("UNKNOWN_TYPE", true, "22:00", "07:00", 1)))))
			.isInstanceOfSatisfying(ApiException.class, ex -> assertThat(ex.getCode()).isEqualTo("INVALID_CATEGORY"));

		assertThatThrownBy(() -> service.savePreferences(USER, new UpdatePreferencesRequest(List.of(
				new PreferenceItemRequest("COMPLAINT", true, "22:00", "22:00", 1)))))
			.isInstanceOfSatisfying(ApiException.class,
					ex -> assertThat(ex.getCode()).isEqualTo("INVALID_QUIET_HOURS"));

		assertThatThrownBy(() -> service.savePreferences(USER, new UpdatePreferencesRequest(List.of(
				new PreferenceItemRequest("COMPLAINT", true, "25:99", "07:00", 1)))))
			.isInstanceOfSatisfying(ApiException.class,
					ex -> assertThat(ex.getCode()).isEqualTo("INVALID_QUIET_HOURS"));

		assertThatThrownBy(() -> service.savePreferences(USER, new UpdatePreferencesRequest(List.of(
				new PreferenceItemRequest("COMPLAINT", true, "22:00", null, 1)))))
			.isInstanceOfSatisfying(ApiException.class,
					ex -> assertThat(ex.getCode()).isEqualTo("INVALID_QUIET_HOURS"));
	}
}
