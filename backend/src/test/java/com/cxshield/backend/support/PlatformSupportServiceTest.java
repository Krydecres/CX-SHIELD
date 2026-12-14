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
import org.springframework.security.oauth2.jwt.Jwt;

import com.cxshield.backend.account.AccountRepository;
import com.cxshield.backend.account.AccountRepository.BusinessRow;
import com.cxshield.backend.account.AccountRepository.MembershipRow;
import com.cxshield.backend.account.AccountRepository.RoleRef;
import com.cxshield.backend.support.SupportTicketRepository.TicketRow;
import com.cxshield.backend.support.SupportTicketService.CreateTicketRequest;

@ExtendWith(MockitoExtension.class)
class PlatformSupportServiceTest {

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
	private final UUID businessId = UUID.randomUUID();
	private final UUID secondBusinessId = UUID.randomUUID();
	private final String token = "jwt";

	@BeforeEach
	void setUp() {
		Clock clock = Clock.fixed(Instant.parse("2026-12-08T10:00:00Z"), ZoneOffset.UTC);
		ticketRepository = new SupportTicketRepository(null, true);
		businessService = new SupportTicketService(ticketRepository, accountRepository, clock);
		service = new PlatformSupportService(adminRepository, ticketRepository, clock);
		lenient().when(jwt.getSubject()).thenReturn(adminId.toString());
	}

	private void mockMemberships() {
		when(accountRepository.findActiveMemberships(token, ownerId)).thenReturn(List.of(
				new MembershipRow(UUID.randomUUID(), businessId, "ACTIVE", new RoleRef("OWNER"),
						new BusinessRow(businessId, "Maison", "Maison Coffee", "F&B", "0901234567", null, "#1E40AF")),
				new MembershipRow(UUID.randomUUID(), secondBusinessId, "ACTIVE", new RoleRef("OWNER"),
						new BusinessRow(secondBusinessId, "Bakery", "Bakery Chain", "F&B", "0907654321", null, "#1E40AF"))));
	}

	private TicketRow createTicket(UUID targetBusinessId, String title) {
		return businessService.create(token, ownerId,
				new CreateTicketRequest(targetBusinessId, "TECHNICAL", "HIGH", title, "Mô tả sự cố", List.of()));
	}

	@Test
	void nonPlatformAdminCannotListTickets() {
		when(adminRepository.isPlatformAdmin(jwt)).thenReturn(false);

		assertThatThrownBy(() -> service.list(jwt, null, null)).hasMessageContaining("vận hành nền tảng");
	}

	@Test
	void platformAdminSeesTicketsAcrossBusinesses() {
		mockMemberships();
		createTicket(businessId, "Lỗi mã QR");
		createTicket(secondBusinessId, "Không in được ấn phẩm");
		when(adminRepository.isPlatformAdmin(jwt)).thenReturn(true);

		var tickets = service.list(jwt, null, null);

		assertThat(tickets).hasSize(2);
		assertThat(tickets).allSatisfy(view -> assertThat(view.businessName()).isEqualTo("Cơ sở demo"));
	}

	@Test
	void replyAssignsAdminAndRecordsFirstResponse() {
		mockMemberships();
		TicketRow ticket = createTicket(businessId, "Lỗi mã QR");
		when(adminRepository.isPlatformAdmin(jwt)).thenReturn(true);

		var replied = service.reply(jwt, ticket.id(), "Đã tiếp nhận và đang kiểm tra.");

		assertThat(replied.ticket().status()).isEqualTo("IN_PROGRESS");
		assertThat(replied.ticket().firstResponseAt()).isNotNull();
		assertThat(replied.ticket().assignedTo()).isEqualTo(adminId);
		assertThat(ticketRepository.findMessages(ticket.id())).hasSize(1);
	}

	@Test
	void changeStatusResolvesAndClosesTicket() {
		mockMemberships();
		TicketRow ticket = createTicket(businessId, "Lỗi mã QR");
		when(adminRepository.isPlatformAdmin(jwt)).thenReturn(true);

		var resolved = service.changeStatus(jwt, ticket.id(), "RESOLVED");
		assertThat(resolved.ticket().resolvedAt()).isNotNull();

		var closed = service.changeStatus(jwt, ticket.id(), "CLOSED");
		assertThat(closed.ticket().closedAt()).isNotNull();
	}

	@Test
	void statsCountsAllOpenTickets() {
		mockMemberships();
		createTicket(businessId, "Lỗi mã QR");
		createTicket(secondBusinessId, "Không in được ấn phẩm");
		when(adminRepository.isPlatformAdmin(jwt)).thenReturn(true);

		var stats = service.stats(jwt);

		assertThat(stats.total()).isEqualTo(2);
		assertThat(stats.open()).isEqualTo(2);
		assertThat(stats.overdue()).isZero();
	}
}
