package com.cxshield.backend.kpi;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Repository;

import com.cxshield.backend.db.Db;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Dữ liệu KPI nhân viên / ca / khu vực (E11.2 · D5-05). Dịch vụ đã kiểm quyền chi nhánh trước khi gọi.
 */
@Repository
public class KpiRepository {

	private final Db db;

	public KpiRepository(Db db) {
		this.db = db;
	}

	// ------------------------------------------------------------------ Cấu hình

	public Optional<SettingsRow> findSettings(UUID branchId, String scope) {
		return db.one(db.service(), SettingsRow.class, """
				select id, branch_id, scope, weights, review_rate_target, bonus_fund, reopen_penalty, notify_zalo
				from kpi_settings where branch_id = ? and scope = ?
				""", branchId, scope);
	}

	public void saveSettings(Map<String, Object> columns) {
		db.upsert(db.service(), "kpi_settings", "branch_id, scope", columns);
	}

	// ------------------------------------------------------------------ Số liệu

	public List<TransactionRow> findTransactions(UUID branchId, Instant from, Instant to) {
		return db.list(db.service(), TransactionRow.class, """
				select pt.paid_at, pt.shift_id, pt.cashier_membership_id, pt.table_code
				from pos_transactions pt
				join pos_integrations pi on pi.id = pt.integration_id
				where pi.branch_id = ? and pt.paid_at >= ? and pt.paid_at < ?
				""", branchId, from, to);
	}

	public List<RatingRow> findRatings(UUID branchId, Instant from, Instant to) {
		return db.list(db.service(), RatingRow.class, """
				select s.started_at, r.star_rating, s.table_or_area_code,
				       q.shift_id as qr_shift_id, q.membership_id as qr_membership_id,
				       pt.shift_id as tx_shift_id, pt.cashier_membership_id as tx_cashier_id, pt.paid_at as tx_paid_at
				from survey_sessions s
				join survey_responses r on r.session_id = s.id
				left join qr_codes q on q.id = s.qr_code_id
				left join pos_transactions pt on pt.id = s.pos_transaction_id
				where s.branch_id = ? and r.star_rating is not null and s.started_at >= ? and s.started_at < ?
				""", branchId, from, to);
	}

	/**
	 * Khiếu nại (góp ý 1–3 sao) của chi nhánh kèm phiếu xử lý mới nhất. reopened = phiếu đã từng được giải quyết /
	 * đóng nhưng hiện mở lại.
	 */
	public List<ComplaintRow> findComplaints(UUID branchId, Instant from, Instant to) {
		return db.list(db.service(), ComplaintRow.class, """
				select coalesce(f.submitted_at, f.created_at) as submitted_at, s.started_at, s.table_or_area_code,
				       q.shift_id as qr_shift_id, pt.shift_id as tx_shift_id, pt.paid_at as tx_paid_at,
				       t.status as ticket_status,
				       (select m.id from memberships m
				        where m.user_id = t.assigned_to_user_id and m.business_id = f.business_id and m.deleted_at is null
				        limit 1) as handler_membership_id,
				       coalesce(t.status not in ('resolved', 'closed') and exists (
				           select 1 from ticket_logs l
				           where l.ticket_id = t.id
				             and (l.action like '%Đã giải quyết%' or l.action like '%Đóng kèm ghi chú%')), false) as reopened
				from feedbacks f
				join survey_responses r on r.id = f.response_id
				join survey_sessions s on s.id = r.session_id
				left join qr_codes q on q.id = s.qr_code_id
				left join pos_transactions pt on pt.id = s.pos_transaction_id
				left join lateral (
				    select it.id, it.status, it.assigned_to_user_id
				    from incident_tickets it where it.feedback_id = f.id
				    order by it.updated_at desc limit 1
				) t on true
				where f.branch_id = ? and r.star_rating <= 3
				  and coalesce(f.submitted_at, f.created_at) >= ? and coalesce(f.submitted_at, f.created_at) < ?
				""", branchId, from, to);
	}

	public List<StaffRow> findStaff(UUID businessId) {
		return db.list(db.service(), StaffRow.class, """
				select m.id, m.staff_code, u.full_name
				from memberships m
				left join users u on u.id = m.user_id
				where m.business_id = ?
				""", businessId);
	}

	// ------------------------------------------------------------------ Dòng

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record SettingsRow(UUID id, @JsonProperty("branch_id") UUID branchId, String scope,
			Map<String, Object> weights, @JsonProperty("review_rate_target") Double reviewRateTarget,
			@JsonProperty("bonus_fund") Long bonusFund, @JsonProperty("reopen_penalty") Long reopenPenalty,
			@JsonProperty("notify_zalo") boolean notifyZalo) {
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record TransactionRow(@JsonProperty("paid_at") Instant paidAt, @JsonProperty("shift_id") UUID shiftId,
			@JsonProperty("cashier_membership_id") UUID cashierMembershipId,
			@JsonProperty("table_code") String tableCode) {
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record RatingRow(@JsonProperty("started_at") Instant startedAt, @JsonProperty("star_rating") Integer starRating,
			@JsonProperty("table_or_area_code") String areaCode, @JsonProperty("qr_shift_id") UUID qrShiftId,
			@JsonProperty("qr_membership_id") UUID qrMembershipId, @JsonProperty("tx_shift_id") UUID txShiftId,
			@JsonProperty("tx_cashier_id") UUID txCashierId, @JsonProperty("tx_paid_at") Instant txPaidAt) {
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record ComplaintRow(@JsonProperty("submitted_at") Instant submittedAt,
			@JsonProperty("started_at") Instant startedAt, @JsonProperty("table_or_area_code") String areaCode,
			@JsonProperty("qr_shift_id") UUID qrShiftId, @JsonProperty("tx_shift_id") UUID txShiftId,
			@JsonProperty("tx_paid_at") Instant txPaidAt, @JsonProperty("ticket_status") String ticketStatus,
			@JsonProperty("handler_membership_id") UUID handlerMembershipId, boolean reopened) {
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record StaffRow(UUID id, @JsonProperty("staff_code") String staffCode,
			@JsonProperty("full_name") String fullName) {
	}

}
