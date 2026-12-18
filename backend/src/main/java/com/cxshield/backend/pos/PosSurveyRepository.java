package com.cxshield.backend.pos;

import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Repository;

import com.cxshield.backend.db.Db;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

/** Cấu hình và dữ liệu khảo sát sau thanh toán (E10.2). Dùng phiên service sau khi dịch vụ đã kiểm quyền. */
@Repository
public class PosSurveyRepository {

	private final Db db;

	public PosSurveyRepository(Db db) {
		this.db = db;
	}

	public Optional<SettingsRow> findSettings(UUID integrationId) {
		return db.one(db.service(), SettingsRow.class, """
				select integration_id, survey_mode, delay_minutes, sms_fallback, message_template, bill_prefix,
				       bill_qr_code_id
				from pos_survey_settings where integration_id = ?
				""", integrationId);
	}

	public void insertSettings(Map<String, Object> columns) {
		db.insert(db.service(), "pos_survey_settings", columns);
	}

	public void updateSettings(UUID integrationId, Map<String, Object> columns) {
		db.updateColumns(db.service(), "pos_survey_settings", columns, "integration_id = ?", integrationId);
	}

	/** Mã QR dùng chung cho mọi bill của một kết nối (survey_sessions.qr_code_id bắt buộc). */
	public UUID createBillQrCode(UUID branchId, String code, String name) {
		return db.insertReturning(db.service(), IdRow.class, "qr_codes",
				Map.of("branch_id", branchId, "code", code, "type", "TABLE", "name", name))
			.map(IdRow::id)
			.orElseThrow();
	}

	/** Tìm hoá đơn theo mã bill trên QR: {bill_prefix}.{mã hoá đơn}. */
	public Optional<BillRow> findBill(String prefix, String invoiceCode) {
		return db.one(db.service(), BillRow.class, """
				select ps.integration_id, ps.bill_qr_code_id, ps.survey_mode, pi.branch_id, b.business_id,
				       q.code as qr_code, pt.id as transaction_id, pt.table_code
				from pos_survey_settings ps
				join pos_integrations pi on pi.id = ps.integration_id
				join branches b on b.id = pi.branch_id
				left join qr_codes q on q.id = ps.bill_qr_code_id
				left join pos_transactions pt on pt.integration_id = ps.integration_id and pt.invoice_code = ?
				where ps.bill_prefix = ?
				""", invoiceCode, prefix);
	}

	public void markTransaction(UUID transactionId, String surveyChannel, String surveyStatus) {
		db.update(db.service(), """
				update pos_transactions set survey_channel = coalesce(?, survey_channel), survey_status = ?,
				       updated_at = now()
				where id = ?
				""", surveyChannel, surveyStatus, transactionId);
	}

	public Optional<TransactionRef> findTransaction(UUID integrationId, String invoiceCode) {
		return db.one(db.service(), TransactionRef.class, """
				select id, survey_status from pos_transactions where integration_id = ? and invoice_code = ?
				""", integrationId, invoiceCode);
	}

	public UUID findOrCreateCustomer(UUID businessId, String phone, String name) {
		Optional<IdRow> existing = db.one(db.service(), IdRow.class,
				"select id from customers where business_id = ? and phone = ? order by created_at limit 1", businessId,
				phone);
		if (existing.isPresent()) {
			return existing.get().id();
		}
		Map<String, Object> body = new java.util.LinkedHashMap<>();
		body.put("business_id", businessId);
		body.put("phone", phone);
		body.put("name", name);
		body.put("source", "POS");
		return db.insertReturning(db.service(), IdRow.class, "customers", body).map(IdRow::id).orElseThrow();
	}

	/** Đưa tin khảo sát vào hàng đợi outbound_messages; ThankYouMessageScheduler gửi khi đến hạn. */
	public void enqueueMessage(UUID customerId, UUID transactionId, String channel, String content, Instant scheduledAt,
			boolean fallbackToSms) {
		Map<String, Object> body = new java.util.LinkedHashMap<>();
		body.put("customer_id", customerId);
		body.put("pos_transaction_id", transactionId);
		body.put("channel", channel);
		body.put("template", "POS_SURVEY");
		body.put("content", content);
		body.put("status", "PENDING");
		body.put("scheduled_at", scheduledAt);
		body.put("fallback_to_sms", fallbackToSms);
		db.insert(db.service(), "outbound_messages", body);
	}

	public Optional<BrandRow> findBrand(UUID integrationId) {
		return db.one(db.service(), BrandRow.class, """
				select coalesce(nullif(bs.display_name, ''), bs.brand_name) as brand_name, br.name as branch_name
				from pos_integrations pi
				join branches br on br.id = pi.branch_id
				join businesses bs on bs.id = br.business_id
				where pi.id = ?
				""", integrationId);
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record SettingsRow(@JsonProperty("integration_id") UUID integrationId,
			@JsonProperty("survey_mode") String surveyMode, @JsonProperty("delay_minutes") int delayMinutes,
			@JsonProperty("sms_fallback") boolean smsFallback, @JsonProperty("message_template") String messageTemplate,
			@JsonProperty("bill_prefix") String billPrefix, @JsonProperty("bill_qr_code_id") UUID billQrCodeId) {
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record BillRow(@JsonProperty("integration_id") UUID integrationId,
			@JsonProperty("bill_qr_code_id") UUID billQrCodeId, @JsonProperty("survey_mode") String surveyMode,
			@JsonProperty("branch_id") UUID branchId, @JsonProperty("business_id") UUID businessId,
			@JsonProperty("qr_code") String qrCode, @JsonProperty("transaction_id") UUID transactionId,
			@JsonProperty("table_code") String tableCode) {
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record TransactionRef(UUID id, @JsonProperty("survey_status") String surveyStatus) {
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record BrandRow(@JsonProperty("brand_name") String brandName, @JsonProperty("branch_name") String branchName) {
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record IdRow(UUID id) {
	}

}
