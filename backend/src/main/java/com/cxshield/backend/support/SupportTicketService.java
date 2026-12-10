package com.cxshield.backend.support;

import java.time.Clock;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import com.cxshield.backend.account.AccountRepository;
import com.cxshield.backend.common.ApiException;
import com.cxshield.backend.common.ExternalUrlValidator;
import com.cxshield.backend.support.SupportTicketRepository.MessageRow;
import com.cxshield.backend.support.SupportTicketRepository.TicketRow;

/** SCRUM-471 / E33.3 — gửi yêu cầu hỗ trợ và theo dõi SLA phản hồi. */
@Service
public class SupportTicketService {

	private static final Map<String, Integer> SLA_HOURS = Map.of("LOW", 72, "NORMAL", 24, "HIGH", 8, "URGENT", 2);
	private static final List<String> EDITABLE_STATUSES = List.of("OPEN", "IN_PROGRESS", "WAITING", "RESOLVED", "CLOSED");

	private final SupportTicketRepository repository;
	private final AccountRepository accountRepository;
	private final Clock clock;

	@Autowired
	public SupportTicketService(SupportTicketRepository repository, AccountRepository accountRepository) {
		this(repository, accountRepository, Clock.systemUTC());
	}

	SupportTicketService(SupportTicketRepository repository, AccountRepository accountRepository, Clock clock) {
		this.repository = repository;
		this.accountRepository = accountRepository;
		this.clock = clock;
	}

	public TicketRow create(String token, UUID userId, CreateTicketRequest request) {
		requireMember(token, userId, request.businessId());
		if (request.title() == null || request.title().isBlank()) {
			throw ApiException.badRequest("TITLE_REQUIRED", "Vui lòng nhập tiêu đề yêu cầu.");
		}
		if (request.description() == null || request.description().isBlank()) {
			throw ApiException.badRequest("DESCRIPTION_REQUIRED", "Vui lòng mô tả vấn đề.");
		}
		String severity = normalizeSeverity(request.severity());
		String type = normalizeType(request.ticketType());
		// SCRUM-596: attachmentUrls được render thành liên kết/ảnh trên D6-06 và console hỗ trợ,
		// nên chỉ nhận URL http/https giống SCRUM-592.
		List<String> attachments = ExternalUrlValidator.requireHttpUrls(request.attachmentUrls(),
				"Đường dẫn tệp đính kèm", "INVALID_ATTACHMENT_URL");
		OffsetDateTime now = OffsetDateTime.now(clock);
		TicketRow row = new TicketRow(UUID.randomUUID(), request.businessId(), userId, type, severity,
				request.title().trim(), request.description().trim(), attachments, "OPEN", null, null, null, null,
				now.plusHours(SLA_HOURS.get(severity)), now, now);
		return repository.insert(row);
	}

	public List<TicketRow> list(String token, UUID userId, UUID businessId, String status) {
		requireMember(token, userId, businessId);
		return repository.findByBusiness(businessId)
			.stream()
			.filter(t -> status == null || status.isBlank() || status.equalsIgnoreCase(t.status()))
			.toList();
	}

	public TicketDetail getDetail(String token, UUID userId, UUID businessId, UUID ticketId) {
		requireMember(token, userId, businessId);
		TicketRow ticket = repository.findById(ticketId)
			.orElseThrow(() -> ApiException.notFound("TICKET_NOT_FOUND", "Không tìm thấy yêu cầu hỗ trợ."));
		if (!businessId.equals(ticket.businessId())) {
			throw ApiException.notFound("TICKET_NOT_FOUND", "Không tìm thấy yêu cầu hỗ trợ.");
		}
		return new TicketDetail(ticket, repository.findMessages(ticketId));
	}

	public TicketRow reply(String token, UUID userId, UUID businessId, UUID ticketId, String content) {
		requireMember(token, userId, businessId);
		TicketRow ticket = repository.findById(ticketId)
			.orElseThrow(() -> ApiException.notFound("TICKET_NOT_FOUND", "Không tìm thấy yêu cầu hỗ trợ."));
		if (!businessId.equals(ticket.businessId())) {
			throw ApiException.notFound("TICKET_NOT_FOUND", "Không tìm thấy yêu cầu hỗ trợ.");
		}
		if (List.of("RESOLVED", "CLOSED").contains(ticket.status())) {
			throw ApiException.badRequest("TICKET_CLOSED", "Ticket đã đóng, không thể phản hồi thêm.");
		}
		if (content == null || content.isBlank()) {
			throw ApiException.badRequest("CONTENT_REQUIRED", "Vui lòng nhập nội dung phản hồi.");
		}
		OffsetDateTime now = OffsetDateTime.now(clock);
		// SCRUM-595: mọi thành viên của cơ sở thuê bao — kể cả OWNER — đều là khách hàng gửi
		// yêu cầu. Chỉ đội vận hành CX-SHIELD (PlatformSupportService) mới là STAFF và mới
		// được chốt mốc SLA first_response_at.
		repository.insertMessage(new MessageRow(UUID.randomUUID(), ticketId, userId, "CUSTOMER", content.trim(), null, now));
		// Ticket đang chờ khách trả lời thì quay lại hàng đợi; các trạng thái khác giữ nguyên,
		// không tự đẩy sang IN_PROGRESS vì việc đó thuộc về đội hỗ trợ.
		String nextStatus = "WAITING".equals(ticket.status()) ? "IN_PROGRESS" : ticket.status();
		repository.updateStatus(ticketId, nextStatus, null, null, null, null, now);
		return repository.findById(ticketId).orElse(ticket);
	}

	public TicketRow changeStatus(String token, UUID userId, UUID businessId, UUID ticketId, String rawStatus) {
		requireOwner(token, userId, businessId);
		TicketRow ticket = repository.findById(ticketId)
			.orElseThrow(() -> ApiException.notFound("TICKET_NOT_FOUND", "Không tìm thấy yêu cầu hỗ trợ."));
		if (!businessId.equals(ticket.businessId())) {
			throw ApiException.notFound("TICKET_NOT_FOUND", "Không tìm thấy yêu cầu hỗ trợ.");
		}
		String status = rawStatus == null ? "RESOLVED" : rawStatus.toUpperCase(Locale.ROOT);
		if (!EDITABLE_STATUSES.contains(status)) {
			throw ApiException.badRequest("INVALID_STATUS", "Trạng thái ticket không hợp lệ.");
		}
		OffsetDateTime now = OffsetDateTime.now(clock);
		repository.updateStatus(ticketId, status, ticket.firstResponseAt(),
				status.equals("RESOLVED") ? now : null, status.equals("CLOSED") ? now : null, userId, now);
		return repository.findById(ticketId).orElse(ticket);
	}

	public List<TicketRow> overdue(String token, UUID userId, UUID businessId) {
		requireMember(token, userId, businessId);
		return repository.findOverdue(businessId, OffsetDateTime.now(clock));
	}

	public TicketStats stats(String token, UUID userId, UUID businessId) {
		requireMember(token, userId, businessId);
		List<TicketRow> rows = repository.findByBusiness(businessId);
		long open = rows.stream().filter(t -> List.of("OPEN", "IN_PROGRESS", "WAITING").contains(t.status())).count();
		long overdue = repository.findOverdue(businessId, OffsetDateTime.now(clock)).size();
		long responded = rows.stream().filter(t -> t.firstResponseAt() != null).count();
		double rate = rows.isEmpty() ? 0 : Math.round(responded * 10000.0 / rows.size()) / 100.0;
		return new TicketStats(rows.size(), open, overdue, rate);
	}

	private void requireMember(String token, UUID userId, UUID businessId) {
		boolean member = accountRepository.findActiveMemberships(token, userId)
			.stream()
			.anyMatch(m -> businessId.equals(m.businessId()));
		if (!member) {
			throw ApiException.notFound("BUSINESS_NOT_FOUND", "Không tìm thấy cơ sở.");
		}
	}

	private void requireOwner(String token, UUID userId, UUID businessId) {
		boolean owner = accountRepository.findActiveMemberships(token, userId)
			.stream()
			.anyMatch(m -> businessId.equals(m.businessId()) && "OWNER".equalsIgnoreCase(m.roleName()));
		if (!owner) {
			throw new ApiException(org.springframework.http.HttpStatus.FORBIDDEN, "FORBIDDEN",
					"Chỉ chủ cơ sở mới được thay đổi trạng thái ticket.");
		}
	}

	static String normalizeSeverity(String raw) {
		if (raw == null || raw.isBlank()) {
			return "NORMAL";
		}
		String value = raw.toUpperCase(Locale.ROOT);
		if (!SLA_HOURS.containsKey(value)) {
			throw ApiException.badRequest("INVALID_SEVERITY", "Mức độ khẩn cấp không hợp lệ.");
		}
		return value;
	}

	static String normalizeType(String raw) {
		if (raw == null || raw.isBlank()) {
			return "OTHER";
		}
		String value = raw.toUpperCase(Locale.ROOT);
		if (!List.of("TECHNICAL", "BILLING", "ACCOUNT", "FEATURE", "OTHER").contains(value)) {
			throw ApiException.badRequest("INVALID_TICKET_TYPE", "Loại yêu cầu không hợp lệ.");
		}
		return value;
	}

	static Duration slaFor(String severity) {
		return Duration.ofHours(SLA_HOURS.get(normalizeSeverity(severity)));
	}

	public record CreateTicketRequest(UUID businessId, String ticketType, String severity, String title,
			String description, List<String> attachmentUrls) {
	}

	public record ReplyRequest(String content) {
	}

	public record StatusRequest(String status) {
	}

	public record TicketDetail(TicketRow ticket, List<MessageRow> messages) {
	}

	public record TicketStats(long total, long open, long overdue, double responseRate) {
	}
}
