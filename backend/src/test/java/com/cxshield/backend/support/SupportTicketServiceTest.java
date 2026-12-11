package com.cxshield.backend.support;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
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

import com.cxshield.backend.account.AccountRepository;
import com.cxshield.backend.account.AccountRepository.BusinessRow;
import com.cxshield.backend.account.AccountRepository.MembershipRow;
import com.cxshield.backend.account.AccountRepository.RoleRef;
import com.cxshield.backend.common.ApiException;
import com.cxshield.backend.support.SupportTicketRepository.TicketRow;
import com.cxshield.backend.support.SupportTicketService.CreateTicketRequest;
import com.cxshield.backend.support.SupportTicketService.TicketStats;

@ExtendWith(MockitoExtension.class)
class SupportTicketServiceTest {

	@Mock
	private AccountRepository accountRepository;

	private SupportTicketService service;
	private final UUID userId = UUID.randomUUID();
	private final UUID businessId = UUID.randomUUID();
	private final String token = "jwt";

	@BeforeEach
	void setUp() {
		service = new SupportTicketService(new SupportTicketRepository(null, true), accountRepository,
				Clock.fixed(Instant.parse("2026-12-08T10:00:00Z"), ZoneOffset.UTC));
	}

	private void mockMembership(String role) {
		when(accountRepository.findActiveMemberships(token, userId)).thenReturn(List.of(new MembershipRow(
				UUID.randomUUID(), businessId, "ACTIVE", new RoleRef(role),
				new BusinessRow(businessId, "Maison", "Maison Coffee", "F&B", "0901234567", null, "#1E40AF"))));
	}

	private TicketRow create(String severity) {
		return service.create(token, userId, new CreateTicketRequest(businessId, "TECHNICAL", severity,
				"Không tạo được mã QR", "Bấm Tạo mã thì báo lỗi 500", List.of()));
	}

	@Test
	void createsTicketWithSeverityBasedSla() {
		mockMembership("OWNER");
		TicketRow urgent = create("URGENT");
		assertThat(urgent.status()).isEqualTo("OPEN");
		assertThat(urgent.slaDueAt().toInstant()).isEqualTo(Instant.parse("2026-12-08T12:00:00Z"));

		mockMembership("OWNER");
		TicketRow low = create("LOW");
		assertThat(low.slaDueAt().toInstant()).isEqualTo(Instant.parse("2026-12-11T10:00:00Z"));
	}

	// SCRUM-595: OWNER của cơ sở là khách hàng, không phải nhân sự hỗ trợ. Tin nhắn phải là
	// CUSTOMER, không được chốt mốc SLA first_response_at và không tự đẩy sang IN_PROGRESS.
	@Test
	void ownerReplyIsCustomerAndDoesNotConsumeSla() {
		mockMembership("OWNER");
		TicketRow ticket = create("NORMAL");

		mockMembership("OWNER");
		TicketRow replied = service.reply(token, userId, businessId, ticket.id(), "Bổ sung: lỗi xảy ra ở chi nhánh 2.");

		assertThat(replied.status()).isEqualTo("OPEN");
		assertThat(replied.firstResponseAt()).isNull();

		var messages = service.getDetail(token, userId, businessId, ticket.id()).messages();
		assertThat(messages).hasSize(1);
		assertThat(messages.getFirst().senderType()).isEqualTo("CUSTOMER");

		mockMembership("OWNER");
		assertThat(service.stats(token, userId, businessId).responseRate()).isZero();
	}

	@Test
	void staffMemberReplyIsAlsoCustomer() {
		mockMembership("OWNER");
		TicketRow ticket = create("HIGH");

		mockMembership("STAFF");
		TicketRow replied = service.reply(token, userId, businessId, ticket.id(), "Tôi gặp lỗi tương tự.");

		assertThat(replied.firstResponseAt()).isNull();
		assertThat(service.getDetail(token, userId, businessId, ticket.id()).messages().getFirst().senderType())
			.isEqualTo("CUSTOMER");
	}

	@Test
	void customerReplyOnWaitingTicketReturnsToInProgress() {
		mockMembership("OWNER");
		TicketRow ticket = create("NORMAL");

		mockMembership("OWNER");
		service.changeStatus(token, userId, businessId, ticket.id(), "WAITING");

		mockMembership("OWNER");
		TicketRow replied = service.reply(token, userId, businessId, ticket.id(), "Đã gửi ảnh chụp màn hình.");

		assertThat(replied.status()).isEqualTo("IN_PROGRESS");
		assertThat(replied.firstResponseAt()).isNull();
	}

	@Test
	void staffCanResolveAndCloseTicket() {
		mockMembership("OWNER");
		TicketRow ticket = create("HIGH");

		mockMembership("OWNER");
		TicketRow resolved = service.changeStatus(token, userId, businessId, ticket.id(), "RESOLVED");
		assertThat(resolved.resolvedAt()).isNotNull();

		mockMembership("OWNER");
		TicketRow closed = service.changeStatus(token, userId, businessId, ticket.id(), "CLOSED");
		assertThat(closed.closedAt()).isNotNull();

		mockMembership("OWNER");
		assertThatThrownBy(() -> service.reply(token, userId, businessId, ticket.id(), "Thêm"))
			.hasMessageContaining("đóng");
	}

	@Test
	void statsCountOpenAndOverdue() {
		mockMembership("OWNER");
		create("NORMAL");
		mockMembership("OWNER");
		create("LOW");

		mockMembership("OWNER");
		TicketStats stats = service.stats(token, userId, businessId);
		assertThat(stats.total()).isEqualTo(2);
		assertThat(stats.open()).isEqualTo(2);
		assertThat(stats.overdue()).isZero();
	}

	// SCRUM-596: tệp đính kèm được render thành liên kết nên phải chặn scheme nguy hiểm.
	@Test
	void createRejectsJavascriptAttachmentUrl() {
		mockMembership("OWNER");

		assertThatThrownBy(() -> service.create(token, userId, new CreateTicketRequest(businessId, "TECHNICAL",
				"NORMAL", "Lỗi QR", "Mô tả", List.of("javascript:alert(1)"))))
			.isInstanceOf(ApiException.class)
			.hasMessageContaining("http:// hoặc https://");

		mockMembership("OWNER");
		assertThat(service.stats(token, userId, businessId).total()).isZero();
	}

	@Test
	void createRejectsMixedAttachmentListWithUnsafeUrl() {
		mockMembership("OWNER");

		assertThatThrownBy(() -> service.create(token, userId, new CreateTicketRequest(businessId, "TECHNICAL",
				"NORMAL", "Lỗi QR", "Mô tả",
				List.of("https://cdn.example.com/ok.png", "javascript:alert(1)"))))
			.isInstanceOf(ApiException.class);
	}

	@Test
	void createAcceptsHttpsAttachmentsAndEmptyList() {
		mockMembership("OWNER");
		TicketRow withImage = service.create(token, userId, new CreateTicketRequest(businessId, "TECHNICAL",
				"NORMAL", "Lỗi QR", "Mô tả", List.of("https://cdn.example.com/ok.png")));
		assertThat(withImage.attachmentUrls()).containsExactly("https://cdn.example.com/ok.png");

		mockMembership("OWNER");
		TicketRow noImage = service.create(token, userId, new CreateTicketRequest(businessId, "TECHNICAL",
				"NORMAL", "Lỗi QR", "Mô tả", null));
		assertThat(noImage.attachmentUrls()).isEmpty();
	}
}
