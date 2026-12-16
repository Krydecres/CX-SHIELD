package com.cxshield.backend.push;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import com.cxshield.backend.account.AccountRepository;
import com.cxshield.backend.account.AccountRepository.BusinessRow;
import com.cxshield.backend.account.AccountRepository.MembershipRow;
import com.cxshield.backend.account.AccountRepository.RoleRef;
import com.cxshield.backend.common.ApiException;
import com.cxshield.backend.mobile.PushDeviceRepository;
import com.cxshield.backend.push.PushNotificationRepository.PushRow;
import com.cxshield.backend.push.PushNotificationService.CreateRequest;

/**
 * QA White-Box Test Suite — SCRUM-528 (E35.2: Thong bao day & deep link).
 * Da retest va xac minh sua xong BUG SCRUM-616 (Medium) tren dev@e4e0112.
 */
class Scrum528PushNotifWbTest {

	private static final String TOKEN = "qa-token";
	private static final Instant NOW = Instant.parse("2026-12-16T05:00:00Z");
	private static final OffsetDateTime NOW_AT = OffsetDateTime.ofInstant(NOW, ZoneOffset.UTC);

	private final UUID userA = UUID.randomUUID();
	private final UUID userB = UUID.randomUUID();
	private final UUID bizA = UUID.randomUUID();
	private final UUID bizB = UUID.randomUUID();
	private final UUID branchA = UUID.randomUUID();

	private AccountRepository accountRepository;
	private PushDeviceRepository deviceRepository;
	private PushNotificationRepository repository;
	private PushNotificationService service;

	@BeforeEach
	void setUp() {
		accountRepository = mock(AccountRepository.class);
		deviceRepository = mock(PushDeviceRepository.class);
		repository = spy(new PushNotificationRepository(null, true));
		repository.clear();
		doReturn(true).when(repository).isActiveMember(bizA, userA);
		doReturn(true).when(repository).isActiveMember(bizB, userB);
		doReturn(false).when(repository).isActiveMember(bizA, userB);
		doReturn(false).when(repository).isActiveMember(bizB, userA);

		PushSender noopSender = new NoopPushSender();
		service = new PushNotificationService(accountRepository, repository, deviceRepository, noopSender,
				Clock.fixed(NOW, ZoneOffset.UTC));

		when(accountRepository.findActiveMemberships(TOKEN, userA)).thenReturn(List.of(
				new MembershipRow(UUID.randomUUID(), bizA, "ACTIVE", new RoleRef("OWNER"),
						new BusinessRow(bizA, "Biz A", "Brand A", "F&B", "0909111111", null, "#1E40AF"))));
		when(accountRepository.findActiveMemberships(TOKEN, userB)).thenReturn(List.of(
				new MembershipRow(UUID.randomUUID(), bizB, "ACTIVE", new RoleRef("OWNER"),
						new BusinessRow(bizB, "Biz B", "Brand B", "F&B", "0909222222", null, "#1E40AF"))));
	}

	@Test
	void tc01_createUrgentNotificationWithDeepLinkAndReadInInbox() {
		UUID sourceId = UUID.randomUUID();
		String deepLink = "/complaints/" + sourceId;
		var createdList = service.create(TOKEN, userA, new CreateRequest(
				bizA, branchA, userA, "COMPLAINT", "URGENT",
				"Khan cap 1 sao", "Khach yeu cau goi lai", deepLink, "FEEDBACK", sourceId));

		assertThat(createdList).hasSize(1);
		var created = createdList.get(0);
		assertThat(created.priority()).isEqualTo("URGENT");
		assertThat(created.deepLink()).isEqualTo(deepLink);
		assertThat(created.read()).isFalse();
		assertThat(service.unreadCount(TOKEN, userA)).isEqualTo(1);

		var marked = service.markRead(userA, created.id());
		assertThat(marked.read()).isTrue();
		assertThat(service.unreadCount(TOKEN, userA)).isEqualTo(0);
	}

	@Test
	void tc02_otherUserCannotMarkReadOrDeletePrivateNotification() {
		PushRow privateNotif = repository.insert(new PushRow(
				null, bizA, branchA, userA, "COMPLAINT", "NORMAL",
				"Private Alert", "Body", "/complaints/1", "FEEDBACK", UUID.randomUUID(),
				null, null, null, NOW_AT));

		assertThatThrownBy(() -> service.markRead(userB, privateNotif.id()))
			.isInstanceOfSatisfying(ApiException.class,
					ex -> assertThat(ex.getStatus()).isEqualTo(HttpStatus.FORBIDDEN));

		assertThatThrownBy(() -> service.delete(userB, privateNotif.id()))
			.isInstanceOfSatisfying(ApiException.class,
					ex -> assertThat(ex.getStatus()).isEqualTo(HttpStatus.FORBIDDEN));
	}

	@Test
	void tc03_markAllReadAndDeleteWorkOnOwnInbox() {
		var n1 = service.create(TOKEN, userA, new CreateRequest(
				bizA, branchA, userA, "COMPLAINT", "NORMAL",
				"Alert 1", "Body 1", "/today", null, null)).get(0);
		var n2 = service.create(TOKEN, userA, new CreateRequest(
				bizA, branchA, userA, "COMPLAINT", "URGENT",
				"Alert 2", "Body 2", "/reviews", null, null)).get(0);

		int changed = service.markAllRead(TOKEN, userA);
		assertThat(changed).isEqualTo(2);
		assertThat(service.unreadCount(TOKEN, userA)).isEqualTo(0);

		service.delete(userA, n1.id());
		assertThat(service.inbox(TOKEN, userA, null, 20).items())
			.extracting(PushNotificationService.PushView::id)
			.containsExactly(n2.id());
	}

	@Test
	void tc04_createRejectsBlankTitleCrossBusinessAndNonMemberTarget() {
		assertThatThrownBy(() -> service.create(TOKEN, userA, new CreateRequest(
				bizA, branchA, userA, "COMPLAINT", "NORMAL",
				"   ", "Body", "/today", null, null)))
			.isInstanceOfSatisfying(ApiException.class,
					ex -> assertThat(ex.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST));

		assertThatThrownBy(() -> service.create(TOKEN, userA, new CreateRequest(
				bizB, branchA, userB, "COMPLAINT", "NORMAL",
				"Cross Biz", "Body", "/today", null, null)))
			.isInstanceOfSatisfying(ApiException.class,
					ex -> assertThat(ex.getStatus()).isEqualTo(HttpStatus.FORBIDDEN));

		// Retest SCRUM-616: target userId khong thuoc bizA bi tu choi 422 RECIPIENT_NOT_IN_BUSINESS
		assertThatThrownBy(() -> service.create(TOKEN, userA, new CreateRequest(
				bizA, branchA, userB, "COMPLAINT", "NORMAL",
				"Cross Target", "Body", "/today", null, null)))
			.isInstanceOfSatisfying(ApiException.class, ex -> {
				assertThat(ex.getStatus().value()).isEqualTo(422);
				assertThat(ex.getCode()).isEqualTo("RECIPIENT_NOT_IN_BUSINESS");
			});
	}

	@Test
	void tc05_verifyScrum616Fixed_crossTenantBroadcastMarkReadRejected() {
		PushRow broadcastBizA = repository.insert(new PushRow(
				null, bizA, branchA, null, "COMPLAINT", "URGENT",
				"Broadcast Biz A", "Internal", "/complaints/abc", "FEEDBACK", UUID.randomUUID(),
				null, null, null, NOW_AT));

		// userB (bizB) bi chan 403 khi markRead thong bao broadcast cua bizA
		assertThatThrownBy(() -> service.markRead(userB, broadcastBizA.id()))
			.isInstanceOfSatisfying(ApiException.class,
					ex -> assertThat(ex.getStatus()).isEqualTo(HttpStatus.FORBIDDEN));

		// userA (thanh vien active cua bizA) duoc phep markRead
		var ok = service.markRead(userA, broadcastBizA.id());
		assertThat(ok.read()).isTrue();
	}

}
