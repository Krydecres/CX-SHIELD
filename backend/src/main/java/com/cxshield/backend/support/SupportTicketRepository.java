package com.cxshield.backend.support;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Repository;

import com.cxshield.backend.config.SmokeTestMode;
import com.cxshield.backend.db.Db;
import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/** Kho ticket hỗ trợ (SCRUM-471 / E33.3). */
@Repository
public class SupportTicketRepository {

	private final Db db;
	private final boolean smokeMode;
	private final Map<UUID, TicketRow> ticketStore = new ConcurrentHashMap<>();
	private final Map<UUID, MessageRow> messageStore = new ConcurrentHashMap<>();

	public SupportTicketRepository() {
		this(null, true);
	}

	@Autowired
	public SupportTicketRepository(Db db, @Autowired(required = false) SmokeTestMode smokeTestMode) {
		this(db, smokeTestMode != null && smokeTestMode.isEnabled());
	}

	SupportTicketRepository(Db db, boolean smokeMode) {
		this.db = db;
		this.smokeMode = smokeMode || db == null || !db.isEnabled();
	}

	/** Jira/E33.3 dùng support_ticket_messages; fallback tên cũ trước khi migrate. */
	private String messageTable() {
		if (smokeMode) {
			return "support_ticket_messages";
		}
		try {
			db.update(db.service(), "select id from support_ticket_messages limit 1");
			return "support_ticket_messages";
		}
		catch (Exception e) {
			return "ticket_messages";
		}
	}

	public List<TicketRow> findByBusiness(UUID businessId) {
		if (smokeMode) {
			return ticketStore.values()
				.stream()
				.filter(t -> businessId.equals(t.businessId()))
				.sorted(Comparator.comparing(TicketRow::createdAt).reversed())
				.toList();
		}
		return db.list(db.service(), TicketRow.class,
				"select * from support_tickets where business_id = ? order by created_at desc", businessId);
	}

	/** D6-13: toàn bộ ticket của mọi cơ sở, lọc theo trạng thái/mức khẩn cấp. */
	public List<TicketRow> findAll(String status, String severity) {
		if (smokeMode) {
			return ticketStore.values()
				.stream()
				.filter(t -> status == null || status.isBlank() || status.equalsIgnoreCase(t.status()))
				.filter(t -> severity == null || severity.isBlank() || severity.equalsIgnoreCase(t.severity()))
				.sorted(Comparator.comparing(TicketRow::createdAt).reversed())
				.toList();
		}
		String statusFilter = status == null || status.isBlank() ? null : status.toUpperCase(java.util.Locale.ROOT);
		String severityFilter = severity == null || severity.isBlank() ? null
				: severity.toUpperCase(java.util.Locale.ROOT);
		return db.list(db.service(), TicketRow.class, """
				select * from support_tickets
				where (?::text is null or status::text = ?::text)
				  and (?::text is null or severity::text = ?::text)
				order by created_at desc
				""", statusFilter, statusFilter, severityFilter, severityFilter);
	}

	/** Tên cơ sở để hiển thị trong console vận hành. */
	public Map<UUID, String> findBusinessNames(Collection<UUID> businessIds) {
		if (businessIds == null || businessIds.isEmpty()) {
			return Map.of();
		}
		Map<UUID, String> names = new LinkedHashMap<>();
		for (UUID businessId : businessIds.stream().distinct().toList()) {
			if (smokeMode) {
				names.put(businessId, "Cơ sở demo");
				continue;
			}
			db.one(db.service(), BusinessRow.class, "select id, brand_name, display_name from businesses where id = ?",
					businessId)
				.ifPresent(row -> names.put(businessId, row.label()));
		}
		return names;
	}

	public Optional<TicketRow> findById(UUID id) {
		if (smokeMode) {
			return Optional.ofNullable(ticketStore.get(id));
		}
		return db.one(db.service(), TicketRow.class, "select * from support_tickets where id = ?", id);
	}

	public TicketRow insert(TicketRow row) {
		if (smokeMode) {
			ticketStore.put(row.id(), row);
			return row;
		}
		Map<String, Object> body = new LinkedHashMap<>();
		body.put("id", row.id());
		body.put("business_id", row.businessId());
		body.put("created_by", row.createdBy());
		body.put("ticket_type", row.ticketType());
		body.put("severity", row.severity());
		body.put("title", row.title());
		body.put("description", row.description());
		body.put("attachment_urls", row.attachmentUrls());
		body.put("status", row.status());
		body.put("sla_due_at", row.slaDueAt().toString());
		body.put("created_at", row.createdAt().toString());
		body.put("updated_at", row.updatedAt().toString());
		return db.insertReturning(db.service(), TicketRow.class, "support_tickets", body).orElseThrow();
	}

	public void updateStatus(UUID id, String status, OffsetDateTime firstResponseAt, OffsetDateTime resolvedAt,
			OffsetDateTime closedAt, UUID assignedTo, OffsetDateTime now) {
		if (smokeMode) {
			TicketRow old = ticketStore.get(id);
			if (old == null) {
				return;
			}
			ticketStore.put(id, new TicketRow(old.id(), old.businessId(), old.createdBy(), old.ticketType(),
					old.severity(), old.title(), old.description(), old.attachmentUrls(), status,
					assignedTo == null ? old.assignedTo() : assignedTo,
					firstResponseAt == null ? old.firstResponseAt() : firstResponseAt,
					resolvedAt == null ? old.resolvedAt() : resolvedAt,
					closedAt == null ? old.closedAt() : closedAt, old.slaDueAt(), old.createdAt(), now));
			return;
		}
		Map<String, Object> body = new LinkedHashMap<>();
		body.put("status", status);
		body.put("updated_at", now.toString());
		if (assignedTo != null) body.put("assigned_to", assignedTo.toString());
		if (firstResponseAt != null) body.put("first_response_at", firstResponseAt.toString());
		if (resolvedAt != null) body.put("resolved_at", resolvedAt.toString());
		if (closedAt != null) body.put("closed_at", closedAt.toString());
		db.updateColumns(db.service(), "support_tickets", body, "id = ?", id);
	}

	public List<MessageRow> findMessages(UUID ticketId) {
		if (smokeMode) {
			return messageStore.values()
				.stream()
				.filter(m -> ticketId.equals(m.ticketId()))
				.sorted(Comparator.comparing(MessageRow::sentAt))
				.toList();
		}
		return db.list(db.service(), MessageRow.class,
				"select * from " + messageTable() + " where ticket_id = ? order by sent_at", ticketId);
	}

	public MessageRow insertMessage(MessageRow row) {
		if (smokeMode) {
			messageStore.put(row.id(), row);
			return row;
		}
		Map<String, Object> body = new LinkedHashMap<>();
		body.put("id", row.id());
		body.put("ticket_id", row.ticketId());
		body.put("sender_id", row.senderId());
		body.put("sender_type", row.senderType());
		body.put("content", row.content());
		body.put("attachment_url", row.attachmentUrl());
		body.put("sent_at", row.sentAt() == null ? null : row.sentAt().toString());
		return db.insertReturning(db.service(), MessageRow.class, messageTable(), body).orElseThrow();
	}

	public List<TicketRow> findOverdue(UUID businessId, OffsetDateTime now) {
		List<TicketRow> rows = new ArrayList<>(findByBusiness(businessId));
		return rows.stream()
			.filter(t -> t.slaDueAt() != null && t.slaDueAt().isBefore(now)
					&& !List.of("RESOLVED", "CLOSED").contains(t.status()))
			.toList();
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record BusinessRow(UUID id, @JsonAlias("brand_name") String brandName,
			@JsonAlias("display_name") String displayName) {

		public String label() {
			return displayName == null || displayName.isBlank() ? brandName : displayName;
		}
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record TicketRow(UUID id, @JsonAlias("business_id") UUID businessId,
			@JsonAlias("created_by") UUID createdBy, @JsonAlias("ticket_type") String ticketType, String severity,
			String title, String description, @JsonAlias("attachment_urls") List<String> attachmentUrls, String status,
			@JsonAlias("assigned_to") UUID assignedTo, @JsonAlias("first_response_at") OffsetDateTime firstResponseAt,
			@JsonAlias("resolved_at") OffsetDateTime resolvedAt, @JsonAlias("closed_at") OffsetDateTime closedAt,
			@JsonAlias("sla_due_at") OffsetDateTime slaDueAt, @JsonAlias("created_at") OffsetDateTime createdAt,
			@JsonAlias("updated_at") OffsetDateTime updatedAt) {
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record MessageRow(UUID id, @JsonAlias("ticket_id") UUID ticketId,
			@JsonAlias("sender_id") UUID senderId, @JsonAlias("sender_type") String senderType, String content,
			@JsonAlias("attachment_url") String attachmentUrl, @JsonAlias("sent_at") OffsetDateTime sentAt) {
	}
}
