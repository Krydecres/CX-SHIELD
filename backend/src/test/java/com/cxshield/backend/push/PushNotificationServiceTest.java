package com.cxshield.backend.push;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.cxshield.backend.account.AccountRepository;
import com.cxshield.backend.account.AccountRepository.MembershipRow;
import com.cxshield.backend.account.AccountRepository.RoleRef;
import com.cxshield.backend.common.ApiException;
import com.cxshield.backend.db.Db;
import com.cxshield.backend.mobile.PushDeviceRepository;
import com.cxshield.backend.mobile.PushDeviceRepository.DeviceRow;
import com.cxshield.backend.push.PushNotificationRepository.MemberRow;
import com.cxshield.backend.push.PushNotificationRepository.PushRow;
import com.cxshield.backend.push.PushNotificationService.CreateRequest;
import com.cxshield.backend.push.PushNotificationService.InboxView;
import com.cxshield.backend.push.PushNotificationService.PushView;
import com.cxshield.backend.push.PushSender.PushMessage;

class PushNotificationServiceTest {

	private static final String TOKEN = "token";

	private static final UUID USER = UUID.randomUUID();

	private static final UUID OTHER = UUID.randomUUID();

	private static final UUID BUSINESS = UUID.randomUUID();

	private static final UUID BRANCH = UUID.randomUUID();

	private static final Instant NOW = Instant.parse("2026-12-09T02:00:00Z");

	private static final OffsetDateTime NOW_AT = OffsetDateTime.ofInstant(NOW, ZoneOffset.UTC);

	private AccountRepository accountRepository;

	private PushDeviceRepository devices;

	private PushNotificationRepository repository;

	private FakeSender sender;

	private PushNotificationService service;

	@BeforeEach
	void setUp() {
		accountRepository = mock(AccountRepository.class);
		devices = mock(PushDeviceRepository.class);
		repository = spy(new PushNotificationRepository(null, true));
		repository.clear();
		sender = new FakeSender();
		service = new PushNotificationService(accountRepository, repository, devices, sender,
				Clock.fixed(NOW, ZoneOffset.UTC));
		when(accountRepository.findActiveMemberships(TOKEN, USER))
			.thenReturn(List.of(membership("OWNER")));
	}

	// ------------------------------------------------------------- hộp thư

	@Test
	void hopThuTraVeThongBaoCuaToiVaDemChuaDoc() {
		repository.insert(row(USER, "URGENT", null));
		repository.insert(row(USER, "NORMAL", NOW_AT));

		InboxView inbox = service.inbox(TOKEN, USER, null, 20);

		assertThat(inbox.total()).isEqualTo(2);
		assertThat(inbox.unread()).isEqualTo(1);
		assertThat(inbox.items()).hasSize(2);
		assertThat(inbox.pushEnabled()).isTrue();
	}

	@Test
	void locChuaDocChiTraVeDongChuaDoc() {
		repository.insert(row(USER, "URGENT", null));
		repository.insert(row(USER, "NORMAL", NOW_AT));

		InboxView inbox = service.inbox(TOKEN, USER, "unread", 20);

		assertThat(inbox.items()).hasSize(1);
		assertThat(inbox.items().get(0).priority()).isEqualTo("URGENT");
	}

	@Test
	void danhDauDaDocTraVeTrangThaiMoi() {
		PushRow saved = repository.insert(row(USER, "URGENT", null));

		var view = service.markRead(USER, saved.id());

		assertThat(view.read()).isTrue();
		assertThat(view.readAt()).isNotNull();
		assertThat(service.unreadCount(TOKEN, USER)).isZero();
	}

	@Test
	void khongChoDanhDauDocThongBaoCuaNguoiKhac() {
		PushRow saved = repository.insert(row(OTHER, "URGENT", null));

		assertThatThrownBy(() -> service.markRead(USER, saved.id())).isInstanceOf(ApiException.class)
			.hasMessageContaining("không phải của bạn");
	}

	// ------------------------------------------------------------- SCRUM-616: IDOR broadcast

	private PushRow broadcastRow(UUID businessId) {
		return new PushRow(UUID.randomUUID(), businessId, BRANCH, null, "COMPLAINT", "NORMAL", "Thông báo chung",
				"Nội dung", "/complaints/x", "COMPLAINT", UUID.randomUUID(), null, null, null, NOW_AT);
	}

	@Test
	void nguoiDungCoSoKhacKhongDanhDauDocDuocBroadcastCuaCoSoNay() {
		UUID businessB = UUID.randomUUID();
		PushRow saved = repository.insert(broadcastRow(businessB));
		when(repository.isActiveMember(businessB, USER)).thenReturn(false);

		assertThatThrownBy(() -> service.markRead(USER, saved.id()))
			.isInstanceOfSatisfying(ApiException.class, ex -> {
				assertThat(ex.getStatus().value()).isEqualTo(403);
				assertThat(ex.getMessage()).contains("không thuộc cơ sở của bạn");
			});
		verify(repository, never()).markRead(any(), any());
		assertThat(repository.findById(saved.id()).orElseThrow().readAt()).isNull();
	}

	@Test
	void thanhVienCungCoSoDanhDauDocDuocBroadcastCuaChinhCoSo() {
		PushRow saved = repository.insert(broadcastRow(BUSINESS));
		when(repository.isActiveMember(BUSINESS, USER)).thenReturn(true);

		var view = service.markRead(USER, saved.id());

		assertThat(view.read()).isTrue();
		assertThat(repository.findById(saved.id()).orElseThrow().readAt()).isNotNull();
	}

	@Test
	void repositoryIsActiveMemberSmokeFailClosedVaSqlDungMembershipActive() {
		// Smoke không có dữ liệu membership: fail-closed thay vì cho qua.
		assertThat(new PushNotificationRepository(null, true).isActiveMember(BUSINESS, USER)).isFalse();

		Db db = mock(Db.class);
		when(db.isEnabled()).thenReturn(true);
		when(db.service()).thenReturn(Db.Session.SERVICE);
		when(db.list(eq(Db.Session.SERVICE), eq(MemberRow.class), anyString(), eq(BUSINESS), eq(USER)))
			.thenReturn(List.of(new MemberRow(USER)));
		PushNotificationRepository real = new PushNotificationRepository(db, false);

		assertThat(real.isActiveMember(BUSINESS, USER)).isTrue();

		org.mockito.ArgumentCaptor<String> sql = org.mockito.ArgumentCaptor.forClass(String.class);
		verify(db).list(eq(Db.Session.SERVICE), eq(MemberRow.class), sql.capture(), eq(BUSINESS), eq(USER));
		assertThat(sql.getValue())
			.contains("from memberships")
			.contains("business_id = ?")
			.contains("user_id = ?")
			.contains("status = 'ACTIVE'");
	}

	@Test
	void danhDauTatCaChiAnhHuongCuaToi() {
		repository.insert(row(USER, "URGENT", null));
		repository.insert(row(USER, "NORMAL", null));
		repository.insert(row(OTHER, "URGENT", null));

		int changed = service.markAllRead(TOKEN, USER);

		assertThat(changed).isEqualTo(2);
		assertThat(repository.findById(repository.findForUser(OTHER, List.of(BUSINESS), true, 10).get(0).id())
			.orElseThrow()
			.readAt()).isNull();
	}

	@Test
	void xoaMotThongBaoThiKhoiHopThuVaGiamSoChuaDoc() {
		PushRow kept = repository.insert(row(USER, "NORMAL", null));
		PushRow removed = repository.insert(row(USER, "URGENT", null));

		service.delete(USER, removed.id());

		InboxView inbox = service.inbox(TOKEN, USER, null, 20);
		assertThat(inbox.items()).extracting(PushView::id).containsExactly(kept.id());
		assertThat(inbox.unread()).isEqualTo(1);
		assertThat(service.unreadCount(TOKEN, USER)).isEqualTo(1);
		assertThat(repository.findById(removed.id())).isEmpty();
	}

	@Test
	void khongChoXoaThongBaoCuaNguoiKhac() {
		PushRow other = repository.insert(row(OTHER, "URGENT", null));

		assertThatThrownBy(() -> service.delete(USER, other.id())).isInstanceOf(ApiException.class)
			.hasMessageContaining("chính bạn");
		assertThat(repository.findById(other.id())).isPresent();
		assertThat(repository.findForUser(OTHER, List.of(BUSINESS), false, 20)).hasSize(1);
	}

	@Test
	void khongChoXoaThongBaoPhatChungCuaCaCoSo() {
		PushRow shared = repository.insert(row(null, "URGENT", null));

		assertThatThrownBy(() -> service.delete(USER, shared.id())).isInstanceOf(ApiException.class)
			.hasMessageContaining("chính bạn");
		assertThat(service.inbox(TOKEN, USER, null, 20).items()).hasSize(1);
	}

	@Test
	void thongBaoDaXoaKhongBiMirrorTaoLai() {
		// Xoá mềm phải giữ dấu vết nguồn: nếu xoá thật, mirrorAlerts trong 6 giờ
		// tới sẽ insert lại đúng sự cố người dùng vừa xoá.
		UUID sourceId = UUID.randomUUID();
		PushRow saved = repository.insert(
				new PushRow(UUID.randomUUID(), BUSINESS, BRANCH, USER, "COMPLAINT", "URGENT", "Có góp ý mới",
						"Nội dung", "/complaints/x", "ALERT", sourceId, null, null, null, NOW_AT));

		service.delete(USER, saved.id());

		assertThat(repository.existsBySource("ALERT", sourceId, USER)).isTrue();
		assertThat(repository.findPendingPush(10)).extracting(PushRow::id).doesNotContain(saved.id());
	}

	// ------------------------------------------------------------- tạo mới

	@Test
	void taoThongBaoPhatChoToanBoThanhVienKhiKhongChiDinhNguoiNhan() {
		when(repository.findActiveMemberIds(BUSINESS)).thenReturn(List.of(USER, OTHER));

		var created = service.create(TOKEN, USER, request(null, "URGENT", "COMPLAINT", UUID.randomUUID()));

		assertThat(created).hasSize(2);
		assertThat(created).allMatch(view -> view.priority().equals("URGENT"));
		assertThat(created.get(0).deepLink()).startsWith("/complaints/");
	}

	@Test
	void taoThongBaoChoMotNguoiCuThe() {
		// SCRUM-616: người nhận phải là thành viên ACTIVE của cơ sở.
		when(repository.isActiveMember(BUSINESS, OTHER)).thenReturn(true);

		var created = service.create(TOKEN, USER, request(OTHER, "NORMAL", null, null));

		assertThat(created).hasSize(1);
		assertThat(created.get(0).deepLink()).isNull();
	}

	@Test
	void taoThongBaoChoNguoiNgoaiCoSoBiTuChoiVaKhongGhiDb() {
		when(repository.isActiveMember(BUSINESS, OTHER)).thenReturn(false);

		assertThatThrownBy(() -> service.create(TOKEN, USER, request(OTHER, "NORMAL", null, null)))
			.isInstanceOfSatisfying(ApiException.class, ex -> {
				assertThat(ex.getStatus().value()).isEqualTo(422);
				assertThat(ex.getCode()).isEqualTo("RECIPIENT_NOT_IN_BUSINESS");
			});
		verify(repository, never()).insert(any());
		assertThat(repository.findForUser(OTHER, List.of(BUSINESS), false, 10)).isEmpty();
	}

	@Test
	void nhanVienKhongDuocTaoThongBao() {
		when(accountRepository.findActiveMemberships(TOKEN, USER)).thenReturn(List.of(membership("CS_STAFF")));

		assertThatThrownBy(() -> service.create(TOKEN, USER, request(USER, "NORMAL", null, null)))
			.isInstanceOf(ApiException.class)
			.hasMessageContaining("chủ cơ sở");
	}

	@Test
	void thieuTieuDeThiBaoLoi() {
		assertThatThrownBy(() -> service.create(TOKEN, USER, new CreateRequest(BUSINESS, BRANCH, USER, null, "NORMAL",
				" ", "nội dung", null, null, null))).isInstanceOf(ApiException.class)
			.hasMessageContaining("tiêu đề");
	}

	// ------------------------------------------------------------- gửi đi

	@Test
	void chuaCauHinhFcmThiKhongDanhDauDaDay() {
		sender.configured = false;
		PushRow saved = repository.insert(row(USER, "URGENT", null));

		var result = service.dispatchPending(10);

		assertThat(result.delivered()).isZero();
		assertThat(result.note()).contains("Chưa cấu hình");
		assertThat(repository.findById(saved.id()).orElseThrow().pushedAt()).isNull();
	}

	@Test
	void dayToiMoiThietBiDangHoatDongVaDanhDauDaDay() {
		sender.configured = true;
		PushRow saved = repository.insert(row(USER, "URGENT", null));
		when(devices.findActive(USER)).thenReturn(List.of(device("tok-1"), device("tok-2")));

		var result = service.dispatchPending(10);

		assertThat(result.delivered()).isEqualTo(2);
		assertThat(sender.sent).containsExactly("tok-1", "tok-2");
		assertThat(repository.findById(saved.id()).orElseThrow().pushedAt()).isNotNull();
	}

	@Test
	void caKhanDiMucUuTienCaoConBinhThuongThiKhong() {
		sender.configured = true;
		repository.insert(row(USER, "URGENT", null));
		when(devices.findActive(USER)).thenReturn(List.of(device("tok")));

		service.dispatchPending(10);

		assertThat(sender.messages).hasSize(1);
		assertThat(sender.messages.get(0).urgent()).isTrue();
	}

	@Test
	void loiGuiThiGhiLaiLoiChuKhongQuetLaiVoHan() {
		sender.configured = true;
		sender.failure = "FCM trả 404: token không còn hiệu lực";
		sender.failureStatus = 404;
		PushRow saved = repository.insert(row(USER, "NORMAL", null));
		when(devices.findActive(USER)).thenReturn(List.of(device("tok")));

		var result = service.dispatchPending(10);

		assertThat(result.failed()).isEqualTo(1);
		PushRow after = repository.findById(saved.id()).orElseThrow();
		assertThat(after.pushedAt()).isNotNull();
		assertThat(after.pushError()).contains("404");
	}

	@Test
	void tokenChetThiThuHoiThietBiDeKhongGoiLaiMai() {
		sender.configured = true;
		sender.failure = "FCM trả 404: UNREGISTERED";
		sender.failureStatus = 404;
		DeviceRow dead = device("tok-da-chet");
		repository.insert(row(USER, "URGENT", null));
		when(devices.findActive(USER)).thenReturn(List.of(dead));

		var result = service.dispatchPending(10);

		assertThat(result.failed()).isEqualTo(1);
		assertThat(result.delivered()).isZero();
		verify(devices).revokeById(dead.id(), NOW_AT);
	}

	@Test
	void loi400KhongPhaiTokenThiKhongThuHoiThietBi() {
		// Payload sai cũng trả 400. Nếu coi mọi 400 là token chết thì một lỗi của
		// chính backend sẽ thu hồi thiết bị của toàn bộ người dùng.
		sender.configured = true;
		sender.failure = "FCM trả 400: INVALID_ARGUMENT";
		sender.failureStatus = 400;
		repository.insert(row(USER, "URGENT", null));
		when(devices.findActive(USER)).thenReturn(List.of(device("tok")));

		service.dispatchPending(10);

		verify(devices, never()).revokeById(any(), any());
	}

	@Test
	void loiMangTamThiThiDeLaiChoVongSau() {
		// Lần gửi lúc 13:29 hôm nay gặp đúng ca này: handshake đứt, backend đánh
		// dấu "đã gửi" rồi không thử lại, thông báo khẩn mất im lặng.
		sender.configured = true;
		sender.failure = "Không gọi được FCM: Remote host terminated the handshake";
		sender.failureStatus = 0;
		PushRow saved = repository.insert(row(USER, "URGENT", null));
		when(devices.findActive(USER)).thenReturn(List.of(device("tok")));

		var result = service.dispatchPending(10);

		assertThat(result.failed()).isEqualTo(1);
		PushRow after = repository.findById(saved.id()).orElseThrow();
		assertThat(after.pushedAt()).isNull();
		assertThat(after.pushError()).isNull();
	}

	@Test
	void loiTamThiQua10PhutThiBoCuoc() {
		// Giới hạn để không quét vô hạn nếu FCM hỏng cấu hình: payload sai hay
		// project sai sẽ trả lỗi mãi, không để hàng đợi phình ra.
		sender.configured = true;
		sender.failure = "Không gọi được FCM: connection reset";
		sender.failureStatus = 0;
		PushRow old = new PushRow(UUID.randomUUID(), BUSINESS, BRANCH, USER, "COMPLAINT", "URGENT",
				"Có góp ý mới", "Nội dung", "/complaints/x", "COMPLAINT", UUID.randomUUID(), null, null, null,
				NOW_AT.minusMinutes(11));
		PushRow saved = repository.insert(old);
		when(devices.findActive(USER)).thenReturn(List.of(device("tok")));

		service.dispatchPending(10);

		PushRow after = repository.findById(saved.id()).orElseThrow();
		assertThat(after.pushedAt()).isNotNull();
		assertThat(after.pushError()).contains("Không gọi được FCM");
	}

	@Test
	void khongCoThietBiThiVanDanhDauDaLay() {
		sender.configured = true;
		PushRow saved = repository.insert(row(USER, "NORMAL", null));
		when(devices.findActive(USER)).thenReturn(List.of());

		service.dispatchPending(10);

		assertThat(repository.findById(saved.id()).orElseThrow().pushError()).contains("Không có thiết bị");
		verify(devices, never()).findActive(OTHER);
	}

	@Test
	void dongDaDayKhongBiQuetLai() {
		sender.configured = true;
		PushRow saved = repository.insert(row(USER, "NORMAL", null));
		repository.markPushed(saved.id(), OffsetDateTime.now(Clock.fixed(NOW, ZoneOffset.UTC)), null);
		when(devices.findActive(USER)).thenReturn(List.of(device("tok")));

		service.dispatchPending(10);

		assertThat(sender.sent).isEmpty();
	}

	@Test
	void mirrorAlertsKhongLamGiKhiChuaCoDuLieuNguon() {
		assertThat(service.mirrorAlerts(50)).isZero();
	}

	@Test
	void chuaChayMigrationThiBaoRo() {
		PushNotificationRepository missing = mock(PushNotificationRepository.class);
		when(missing.isAvailable()).thenReturn(false);
		PushNotificationService guarded = new PushNotificationService(accountRepository, missing, devices, sender,
				Clock.fixed(NOW, ZoneOffset.UTC));

		assertThatThrownBy(() -> guarded.inbox(TOKEN, USER, null, 10)).isInstanceOf(ApiException.class)
			.hasMessageContaining("n6_e35_2_push_notifications.sql");
	}

	// ------------------------------------------------------------- tiện ích

	private MembershipRow membership(String role) {
		return new MembershipRow(UUID.randomUUID(), BUSINESS, "ACTIVE", new RoleRef(role), null);
	}

	private PushRow row(UUID userId, String priority, OffsetDateTime readAt) {
		return new PushRow(UUID.randomUUID(), BUSINESS, BRANCH, userId, "COMPLAINT", priority, "Có góp ý mới",
				"Nội dung", "/complaints/" + UUID.randomUUID(), "COMPLAINT", UUID.randomUUID(), readAt, null, null,
				OffsetDateTime.now(Clock.fixed(NOW, ZoneOffset.UTC)));
	}

	private CreateRequest request(UUID userId, String priority, String sourceType, UUID sourceId) {
		return new CreateRequest(BUSINESS, BRANCH, userId, "COMPLAINT", priority, "Có góp ý mới", "Nội dung", null,
				sourceType, sourceId);
	}

	private DeviceRow device(String token) {
		return new DeviceRow(UUID.randomUUID(), USER, UUID.randomUUID().toString(), "android", token, "1.0.0", null,
				null);
	}

	/** Nhà cung cấp giả: ghi lại token đã gửi, có thể cấu hình lỗi. */
	private static final class FakeSender implements PushSender {

		private boolean configured = true;

		private String failure;

		private int failureStatus;

		private final List<String> sent = new ArrayList<>();

		private final List<PushMessage> messages = new ArrayList<>();

		@Override
		public boolean isConfigured() {
			return configured;
		}

		@Override
		public String name() {
			return "fake";
		}

		@Override
		public void send(String deviceToken, PushMessage message) {
			if (failure != null) {
				throw new PushSendException(failure, failureStatus, null);
			}
			sent.add(deviceToken);
			messages.add(message);
		}
	}
}
