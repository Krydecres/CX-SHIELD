package com.cxshield.backend.ai;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Repository;

import com.cxshield.backend.db.Db;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

/** Số liệu và cấu hình cho bản tin AI định kỳ (E11.3 · D5-04). Phiên service; luôn lọc theo cơ sở. */
@Repository
public class DigestRepository {

	private final Db db;

	public DigestRepository(Db db) {
		this.db = db;
	}

	public boolean isEnabled() {
		return db.isEnabled();
	}

	// ------------------------------------------------------------------ Cấu hình

	public Optional<SettingsRow> findSettings(UUID businessId) {
		return db.one(db.service(), SettingsRow.class, """
				select business_id, is_enabled, frequency, send_day_time, channels, sections, extra_recipients,
				       last_sent_period, last_error
				from ai_report_settings where business_id = ?
				""", businessId);
	}

	public List<SettingsRow> findEnabledSettings() {
		return db.list(db.service(), SettingsRow.class, """
				select business_id, is_enabled, frequency, send_day_time, channels, sections, extra_recipients,
				       last_sent_period, last_error
				from ai_report_settings where is_enabled = true
				""");
	}

	public void saveSettings(Map<String, Object> columns) {
		db.upsert(db.service(), "ai_report_settings", "business_id", columns);
	}

	public void markSent(UUID businessId, String period, String error) {
		db.update(db.service(), """
				update ai_report_settings set last_sent_period = coalesce(?, last_sent_period), last_error = ?,
				       updated_at = now()
				where business_id = ?
				""", period, error, businessId);
	}

	// ------------------------------------------------------------------ Số liệu kỳ

	public Totals totals(UUID businessId, Instant from, Instant to) {
		return db.one(db.service(), Totals.class, """
				select
				  (select count(*) from survey_sessions s where s.business_id = ? and s.started_at >= ? and s.started_at < ?)
				      as scans,
				  (select count(*) from survey_sessions s join survey_responses r on r.session_id = s.id
				   where s.business_id = ? and s.started_at >= ? and s.started_at < ? and r.star_rating is not null)
				      as rated,
				  (select count(*) from survey_sessions s join survey_responses r on r.session_id = s.id
				   where s.business_id = ? and s.started_at >= ? and s.started_at < ? and r.star_rating >= 4) as satisfied,
				  (select count(*) from survey_sessions s join survey_responses r on r.session_id = s.id
				   where s.business_id = ? and s.started_at >= ? and s.started_at < ? and r.redirect_clicked_at is not null)
				      as redirects,
				  (select count(*) from feedbacks f join survey_responses r on r.id = f.response_id
				   where f.business_id = ? and r.star_rating <= 3
				     and coalesce(f.submitted_at, f.created_at) >= ? and coalesce(f.submitted_at, f.created_at) < ?)
				      as complaints,
				  (select count(*) from feedbacks f join survey_responses r on r.id = f.response_id
				   join lateral (select it.status from incident_tickets it where it.feedback_id = f.id
				                 order by it.updated_at desc limit 1) t on true
				   where f.business_id = ? and r.star_rating <= 3 and t.status in ('resolved', 'closed')
				     and coalesce(f.submitted_at, f.created_at) >= ? and coalesce(f.submitted_at, f.created_at) < ?)
				      as resolved
				""", businessId, from, to, businessId, from, to, businessId, from, to, businessId, from, to, businessId,
				from, to, businessId, from, to)
			.orElse(new Totals(0, 0, 0, 0, 0, 0));
	}

	public List<BranchLine> branches(UUID businessId, Instant from, Instant to) {
		return db.list(db.service(), BranchLine.class, """
				select b.name, count(s.id) as scans, count(r.star_rating) as rated,
				       count(*) filter (where r.star_rating >= 4) as satisfied
				from branches b
				left join survey_sessions s on s.branch_id = b.id and s.started_at >= ? and s.started_at < ?
				left join survey_responses r on r.session_id = s.id
				where b.business_id = ? and b.deleted_at is null
				group by b.id, b.name
				order by b.name
				""", from, to, businessId);
	}

	public List<TopicLine> topics(UUID businessId, Instant from, Instant to) {
		return db.list(db.service(), TopicLine.class, """
				select t.name, count(distinct f.id) as total
				from feedback_topic_links l
				join feedback_topics t on t.id = l.topic_id
				join feedbacks f on f.id = l.feedback_id
				where f.business_id = ? and coalesce(f.submitted_at, f.created_at) >= ?
				  and coalesce(f.submitted_at, f.created_at) < ?
				group by t.name order by total desc limit 5
				""", businessId, from, to);
	}

	public Optional<String> businessName(UUID businessId) {
		return db.one(db.service(), NameRow.class,
				"select coalesce(nullif(display_name, ''), brand_name) as name from businesses where id = ?", businessId)
			.map(NameRow::name);
	}

	/** Email các Chủ cơ sở đang hoạt động. */
	public List<String> ownerEmails(UUID businessId) {
		return db.list(db.service(), NameRow.class, """
				select u.email as name from memberships m
				join roles r on r.id = m.role_id
				join users u on u.id = m.user_id
				where m.business_id = ? and m.deleted_at is null and upper(m.status) = 'ACTIVE'
				  and r.name::text = 'OWNER' and u.email is not null
				""", businessId).stream().map(NameRow::name).toList();
	}

	public List<UUID> branchIds(UUID businessId) {
		return db.list(db.service(), IdRow.class,
				"select id from branches where business_id = ? and deleted_at is null", businessId)
			.stream()
			.map(IdRow::id)
			.toList();
	}

	// ------------------------------------------------------------------ Bản tin

	public Optional<ReportRow> insertReport(Map<String, Object> columns) {
		return db.insertReturning(db.service(), ReportRow.class, "ai_reports", columns);
	}

	public Optional<ReportRow> findReport(UUID businessId, UUID id) {
		return db.one(db.service(), ReportRow.class, """
				select id, type, period, summary, details, confidence, sent_at, created_at
				from ai_reports where business_id = ? and id = ?
				""", businessId, id);
	}

	public List<ReportRow> findReports(UUID businessId, String type, int limit) {
		return db.list(db.service(), ReportRow.class, """
				select id, type, period, summary, details, confidence, sent_at, created_at
				from ai_reports where business_id = ? and type = ? order by created_at desc limit ?
				""", businessId, type, limit);
	}

	public void markReportSent(UUID id, Instant sentAt) {
		db.update(db.service(), "update ai_reports set sent_at = ?, updated_at = now() where id = ?", sentAt, id);
	}

	// ------------------------------------------------------------------ Dòng

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record SettingsRow(@JsonProperty("business_id") UUID businessId, @JsonProperty("is_enabled") boolean enabled,
			String frequency, @JsonProperty("send_day_time") String sendDayTime, List<String> channels,
			List<String> sections, @JsonProperty("extra_recipients") List<String> extraRecipients,
			@JsonProperty("last_sent_period") String lastSentPeriod, @JsonProperty("last_error") String lastError) {
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record Totals(long scans, long rated, long satisfied, long redirects, long complaints, long resolved) {
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record BranchLine(String name, long scans, long rated, long satisfied) {
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record TopicLine(String name, long total) {
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record ReportRow(UUID id, String type, String period, String summary, Map<String, Object> details,
			String confidence, @JsonProperty("sent_at") Instant sentAt, @JsonProperty("created_at") Instant createdAt) {
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record NameRow(String name) {
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record IdRow(UUID id) {
	}

}
