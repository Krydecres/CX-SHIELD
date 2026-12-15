package com.cxshield.backend.billing;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.springframework.stereotype.Repository;

import com.cxshield.backend.billing.BillingRepository.PaymentRow;
import com.cxshield.backend.db.Db;

/**
 * Ghi payments và kích hoạt thuê bao bằng service role: người dùng không có quyền ghi các bảng này,
 * và cổng thanh toán gọi về không kèm token đăng nhập.
 */
@Repository
public class PaymentAdminRepository {

	static final String PAYMENT_COLUMNS = "id, business_id, plan_id, billing_cycle, transaction_code, amount, status, "
			+ "gateway_response_code, paid_at";

	private final Db db;

	public PaymentAdminRepository(Db db) {
		this.db = db;
	}

	public boolean isEnabled() {
		return db.isEnabled();
	}

	public void insertPayment(Map<String, Object> values) {
		db.insert(db.service(), "payments", values);
	}

	public Optional<PaymentRow> findByTransactionCode(String transactionCode) {
		return db.one(db.service(), PaymentRow.class,
				"select " + PAYMENT_COLUMNS + " from payments where transaction_code = ?", transactionCode);
	}

	/**
	 * Chỉ đổi dòng còn PENDING để không ghi đè thanh toán đã thành công.
	 */
	public void markFailed(String transactionCode, String responseCode) {
		db.update(db.service(), """
				update payments set status = 'FAILED', gateway_response_code = ?
				where transaction_code = ? and status = 'PENDING'
				""", responseCode, transactionCode);
	}

	/**
	 * @return CONFIRMED, ALREADY_CONFIRMED, NOT_PENDING hoặc NOT_FOUND
	 */
	public String confirmSuccess(String transactionCode, String gatewayTxnId, String responseCode) {
		return db.value(db.service(), String.class, """
				select to_json(confirm_payment_success(p_transaction_code => ?, p_gateway_txn_id => ?,
				                                       p_response_code => ?))::text
				""", transactionCode, gatewayTxnId, responseCode);
	}

}
