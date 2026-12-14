package com.cxshield.backend.support;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;

import com.cxshield.backend.common.ApiException;
import com.cxshield.backend.support.SupportTicketRepository.MessageRow;
import com.cxshield.backend.support.SupportTicketRepository.TicketRow;

/**
 * D6-13 / E36.4 — console vận hành nền tảng: xem ticket của mọi cơ sở,
 * phản hồi và đóng ticket mà không cần truy cập từng cơ sở.
 */
@Service
public class PlatformSupportService {

	private static final List<String> STATUSES = List.of("OPEN", "IN_PROGRESS", "WAITING", "RESOLVED", "CLOSED");

	private final PlatformAdminRepository adminRepository;
	private final SupportTicketRepository ticketRepository;
	private final Clock clock;

	@Autowired
	public PlatformSupportService(PlatformAdminRepository adminRepository, SupportTicketRepository ticketRepository) {
		this(adminRepository, ticketRepository, Clock.systemUTC());
	}

	PlatformSupportService(PlatformAdminRepository adminRepository, SupportTicketRepository ticketRepository,
			Clock clock) {
		this.adminRepository = adminRepository;
		this.ticketRepository = ticketRepository;
		this.clock = clock;
	}

	public boolean hasAccess(Jwt jwt) {
		return adminRepository.isPlatformAdmin(jwt);
	}

	public void requireAccess(Jwt jwt) {
		if (!hasAccess(jwt)) {
			throw new ApiException(HttpStatus.FORBIDDEN, "PLATFORM_ADMIN_REQUIRED",
					"Chỉ nhân sự vận hành nền tảng mới được truy cập console hỗ trợ.");
		}
	}

	public List<PlatformTicketView> list(Jwt jwt, String status, String severity) {
		requireAccess(jwt);
		List<TicketRow> rows = ticketRepository.findAll(status, severity);
		Map<UUID, String> names = ticketRepository.findBusinessNames(rows.stream().map(TicketRow::businessId).toList());
		return rows.stream()
			.map(ticket -> new PlatformTicketView(ticket, names.getOrDefault(ticket.businessId(), "—")))
			.toList();
	}

	public PlatformTicketDetail detail(Jwt jwt, UUID ticketId) {
		requireAccess(jwt);
		TicketRow ticket = findTicket(ticketId);
		return new PlatformTicketDetail(view(ticket), ticketRepository.findMessages(ticketId));
	}

	public PlatformTicketView reply(Jwt jwt, UUID ticketId, String content) {
		requireAccess(jwt);
		TicketRow ticket = findTicket(ticketId);
		if (List.of("RESOLVED", "CLOSED").contains(ticket.status())) {
			throw ApiException.badRequest("TICKET_CLOSED", "Ticket đã đóng, không thể phản hồi thêm.");
		}
		if (content == null || content.isBlank()) {
			throw ApiException.badRequest("CONTENT_REQUIRED", "Vui lòng nhập nội dung phản hồi.");
		}
		UUID adminId = userId(jwt);
		OffsetDateTime now = OffsetDateTime.now(clock);
		ticketRepository.insertMessage(
				new MessageRow(UUID.randomUUID(), ticketId, adminId, "STAFF", content.trim(), null, now));
		String nextStatus = "OPEN".equals(ticket.status()) ? "IN_PROGRESS" : ticket.status();
		OffsetDateTime firstResponse = ticket.firstResponseAt() == null ? now : null;
		UUID assignedTo = ticket.assignedTo() == null ? adminId : null;
		ticketRepository.updateStatus(ticketId, nextStatus, firstResponse, null, null, assignedTo, now);
		return view(ticketRepository.findById(ticketId).orElse(ticket));
	}

	public PlatformTicketView changeStatus(Jwt jwt, UUID ticketId, String rawStatus) {
		requireAccess(jwt);
		TicketRow ticket = findTicket(ticketId);
		String status = rawStatus == null || rawStatus.isBlank() ? "RESOLVED"
				: rawStatus.toUpperCase(Locale.ROOT);
		if (!STATUSES.contains(status)) {
			throw ApiException.badRequest("INVALID_STATUS", "Trạng thái ticket không hợp lệ.");
		}
		OffsetDateTime now = OffsetDateTime.now(clock);
		UUID assignedTo = ticket.assignedTo() == null ? userId(jwt) : null;
		ticketRepository.updateStatus(ticketId, status, ticket.firstResponseAt(),
				"RESOLVED".equals(status) ? now : null, "CLOSED".equals(status) ? now : null, assignedTo, now);
		return view(ticketRepository.findById(ticketId).orElse(ticket));
	}

	public PlatformStats stats(Jwt jwt) {
		requireAccess(jwt);
		List<TicketRow> rows = ticketRepository.findAll(null, null);
		OffsetDateTime now = OffsetDateTime.now(clock);
		long open = rows.stream().filter(t -> List.of("OPEN", "IN_PROGRESS", "WAITING").contains(t.status())).count();
		long overdue = rows.stream()
			.filter(t -> t.slaDueAt() != null && t.slaDueAt().isBefore(now))
			.filter(t -> !List.of("RESOLVED", "CLOSED").contains(t.status()))
			.count();
		long responded = rows.stream().filter(t -> t.firstResponseAt() != null).count();
		double rate = rows.isEmpty() ? 0 : Math.round(responded * 10000.0 / rows.size()) / 100.0;
		return new PlatformStats(rows.size(), open, overdue, rate);
	}

	private TicketRow findTicket(UUID ticketId) {
		return ticketRepository.findById(ticketId)
			.orElseThrow(() -> ApiException.notFound("TICKET_NOT_FOUND", "Không tìm thấy yêu cầu hỗ trợ."));
	}

	private PlatformTicketView view(TicketRow ticket) {
		String businessName = ticketRepository.findBusinessNames(List.of(ticket.businessId()))
			.getOrDefault(ticket.businessId(), "—");
		return new PlatformTicketView(ticket, businessName);
	}

	private static UUID userId(Jwt jwt) {
		return UUID.fromString(jwt.getSubject());
	}

	public record PlatformTicketView(TicketRow ticket, String businessName) {
	}

	public record PlatformTicketDetail(PlatformTicketView ticket, List<MessageRow> messages) {
	}

	public record PlatformStats(long total, long open, long overdue, double responseRate) {
	}

	public record ReplyRequest(String content) {
	}

	public record StatusRequest(String status) {
	}
}
