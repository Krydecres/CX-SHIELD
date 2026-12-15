package com.cxshield.backend.support;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.jwt.Jwt;

import com.cxshield.backend.account.AccountRepository;
import com.cxshield.backend.account.AccountRepository.BusinessRow;
import com.cxshield.backend.account.AccountRepository.MembershipRow;
import com.cxshield.backend.account.AccountRepository.RoleRef;
import com.cxshield.backend.common.ApiException;
import com.cxshield.backend.support.SupportTicketService.CreateTicketRequest;

/**
 * QA White-Box Test Suite — SCRUM-543 (E36.4: Xu ly ticket phia van hanh).
 */
@ExtendWith(MockitoExtension.class)
class Scrum543PlatformTicketsWbTest {

	@Mock
	private PlatformAdminRepository adminRepository;
	@Mock
	private AccountRepository accountRepository;
	@Mock
	private Jwt jwt;

	private SupportTicketRepository ticketRepository;
	private SupportTicketService businessService;
	private PlatformSupportService service;

	private final UUID adminId = UUID.randomUUID();
	private final UUID ownerId = UUID.randomUUID();
	private final UUID bizId = UUID.randomUUID();
	private final String token = "qa-jwt";

	@BeforeEach
	void setUp() {
		Clock clock = Clock.fixed(Instant.parse("2026-12-15T14:00:00Z"), ZoneOffset.UTC);
		ticketRepository = new SupportTicketRepository(null, true);
		businessService = new SupportTicketService(ticketRepository, accountRepository, clock);
		service = new PlatformSupportService(adminRepository, ticketRepository, clock);
		lenient().when(jwt.getSubject()).thenReturn(adminId.toString());
		lenient().when(accountRepository.findActiveMemberships(token, ownerId)).thenReturn(List.of(
				new MembershipRow(UUID.randomUUID(), bizId, "ACTIVE", new RoleRef("OWNER"),
						new BusinessRow(bizId, "QA Cafe", "QA Cafe", "F&B", "0909123456", null, "#1E40AF"))));
	}

	@Test
	void tc01_nonPlatformAdminBlockedFromAllOperations() {
		when(adminRepository.isPlatformAdmin(jwt)).thenReturn(false);

		assertThat(service.hasAccess(jwt)).isFalse();
		assertThatThrownBy(() -> service.list(jwt, null, null))
			.isInstanceOfSatisfying(ApiException.class, ex -> {
				assertThat(ex.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
				assertThat(ex.getCode()).isEqualTo("PLATFORM_ADMIN_REQUIRED");
			});
		assertThatThrownBy(() -> service.stats(jwt))
			.isInstanceOfSatisfying(ApiException.class, ex -> assertThat(ex.getCode()).isEqualTo("PLATFORM_ADMIN_REQUIRED"));
		assertThatThrownBy(() -> service.reply(jwt, UUID.randomUUID(), "hello"))
			.isInstanceOfSatisfying(ApiException.class, ex -> assertThat(ex.getCode()).isEqualTo("PLATFORM_ADMIN_REQUIRED"));
		assertThatThrownBy(() -> service.changeStatus(jwt, UUID.randomUUID(), "CLOSED"))
			.isInstanceOfSatisfying(ApiException.class, ex -> assertThat(ex.getCode()).isEqualTo("PLATFORM_ADMIN_REQUIRED"));
	}

	@Test
	void tc02_platformAdminFiltersByStatusAndSeverity() {
		var t1 = businessService.create(token, ownerId,
				new CreateTicketRequest(bizId, "TECHNICAL", "URGENT", "QR loi", "Mo ta 1", List.of()));
		businessService.create(token, ownerId,
				new CreateTicketRequest(bizId, "BILLING", "LOW", "Hoa don", "Mo ta 2", List.of()));
		when(adminRepository.isPlatformAdmin(jwt)).thenReturn(true);

		var urgent = service.list(jwt, "OPEN", "URGENT");
		assertThat(urgent).hasSize(1);
		assertThat(urgent.get(0).ticket().id()).isEqualTo(t1.id());
	}

	@Test
	void tc03_replyRecordsFirstResponseAndChangeStatusToResolvedAndClosed() {
		var ticket = businessService.create(token, ownerId,
				new CreateTicketRequest(bizId, "TECHNICAL", "HIGH", "Khong gui duoc ZNS", "Chi tiet", List.of()));
		when(adminRepository.isPlatformAdmin(jwt)).thenReturn(true);

		var afterReply = service.reply(jwt, ticket.id(), "Da tiep nhan va kiem tra.");
		assertThat(afterReply.ticket().status()).isEqualTo("IN_PROGRESS");
		assertThat(afterReply.ticket().firstResponseAt()).isNotNull();
		assertThat(service.detail(jwt, ticket.id()).messages()).hasSize(1);

		var resolved = service.changeStatus(jwt, ticket.id(), "RESOLVED");
		assertThat(resolved.ticket().status()).isEqualTo("RESOLVED");
		assertThat(resolved.ticket().resolvedAt()).isNotNull();

		var closed = service.changeStatus(jwt, ticket.id(), "CLOSED");
		assertThat(closed.ticket().status()).isEqualTo("CLOSED");
		assertThatThrownBy(() -> service.reply(jwt, ticket.id(), "Reply sau khi dong"))
			.isInstanceOfSatisfying(ApiException.class, ex -> assertThat(ex.getCode()).isEqualTo("TICKET_CLOSED"));
	}

	@Test
	void tc04_rejectsBlankReplyInvalidStatusAndUnknownTicket() {
		var ticket = businessService.create(token, ownerId,
				new CreateTicketRequest(bizId, "TECHNICAL", "NORMAL", "Test", "Body", List.of()));
		when(adminRepository.isPlatformAdmin(jwt)).thenReturn(true);

		assertThatThrownBy(() -> service.reply(jwt, ticket.id(), "   "))
			.isInstanceOfSatisfying(ApiException.class, ex -> assertThat(ex.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST));
		assertThatThrownBy(() -> service.changeStatus(jwt, ticket.id(), "INVALID_STATE"))
			.isInstanceOfSatisfying(ApiException.class, ex -> assertThat(ex.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST));
		assertThatThrownBy(() -> service.detail(jwt, UUID.randomUUID()))
			.isInstanceOfSatisfying(ApiException.class, ex -> assertThat(ex.getStatus()).isEqualTo(HttpStatus.NOT_FOUND));
	}

	@Test
	void tc05_statsCountsOpenAndResponseRateAcrossTickets() {
		var t1 = businessService.create(token, ownerId,
				new CreateTicketRequest(bizId, "TECHNICAL", "HIGH", "T1", "B1", List.of()));
		var t2 = businessService.create(token, ownerId,
				new CreateTicketRequest(bizId, "TECHNICAL", "LOW", "T2", "B2", List.of()));
		when(adminRepository.isPlatformAdmin(jwt)).thenReturn(true);
		service.reply(jwt, t1.id(), "Handling");
		service.changeStatus(jwt, t2.id(), "CLOSED");

		var stats = service.stats(jwt);
		assertThat(stats.total()).isEqualTo(2);
		assertThat(stats.open()).isEqualTo(1);
		assertThat(stats.responseRate()).isEqualTo(50.0);
	}

}
