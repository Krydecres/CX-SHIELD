package com.cxshield.backend.report;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Repository;

import com.cxshield.backend.db.Db;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Dữ liệu thô cho báo cáo doanh thu &amp; đánh giá theo ca / thu ngân (E10.3 · D5-09) và KPI ca (E11.2).
 * Dịch vụ đã kiểm quyền chi nhánh trước khi gọi; mọi truy vấn lọc theo chi nhánh.
 */
@Repository
public class ShiftReportRepository {

	private final Db db;

	public ShiftReportRepository(Db db) {
		this.db = db;
	}

	/** Hoá đơn POS đã thanh toán của chi nhánh (hoá đơn huỷ không được lưu khi nhận từ POS). */
	public List<TransactionRow> findTransactions(UUID branchId, Instant from, Instant to) {
		return db.list(db.service(), TransactionRow.class, """
				select pt.id, pt.paid_at, pt.amount, pt.shift_id, pt.cashier_membership_id
				from pos_transactions pt
				join pos_integrations pi on pi.id = pt.integration_id
				where pi.branch_id = ? and pt.paid_at >= ? and pt.paid_at < ?
				""", branchId, from, to);
	}

	/** Lượt đánh giá (có số sao) kèm các dấu vết để gán ca / nhân viên: mã QR theo ca / nhân viên, hoá đơn POS. */
	public List<RatingRow> findRatings(UUID branchId, Instant from, Instant to) {
		return db.list(db.service(), RatingRow.class, """
				select s.started_at, r.star_rating,
				       q.shift_id as qr_shift_id, q.membership_id as qr_membership_id,
				       pt.shift_id as tx_shift_id, pt.cashier_membership_id as tx_cashier_id, pt.paid_at as tx_paid_at
				from survey_sessions s
				join survey_responses r on r.session_id = s.id
				left join qr_codes q on q.id = s.qr_code_id
				left join pos_transactions pt on pt.id = s.pos_transaction_id
				where s.branch_id = ? and r.star_rating is not null and s.started_at >= ? and s.started_at < ?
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

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record TransactionRow(UUID id, @JsonProperty("paid_at") Instant paidAt, Long amount,
			@JsonProperty("shift_id") UUID shiftId, @JsonProperty("cashier_membership_id") UUID cashierMembershipId) {
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record RatingRow(@JsonProperty("started_at") Instant startedAt, @JsonProperty("star_rating") Integer starRating,
			@JsonProperty("qr_shift_id") UUID qrShiftId, @JsonProperty("qr_membership_id") UUID qrMembershipId,
			@JsonProperty("tx_shift_id") UUID txShiftId, @JsonProperty("tx_cashier_id") UUID txCashierId,
			@JsonProperty("tx_paid_at") Instant txPaidAt) {
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record StaffRow(UUID id, @JsonProperty("staff_code") String staffCode,
			@JsonProperty("full_name") String fullName) {
	}

}
