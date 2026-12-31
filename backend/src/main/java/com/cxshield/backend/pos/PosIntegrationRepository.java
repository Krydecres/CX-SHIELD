package com.cxshield.backend.pos;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Repository;

import com.cxshield.backend.db.Db;
import com.cxshield.backend.shift.ShiftRepository.ShiftRow;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

/** Đọc / ghi bảng pos_integrations và pos_transactions (E10.1). */
@Repository
public class PosIntegrationRepository {

	private static final String INTEGRATION_SELECT = """
			select pi.id, pi.branch_id, b.business_id, pi.provider, pi.connection_name, pi.client_id, pi.client_secret,
			       pi.webhook_url, pi.field_mapping, pi.status, pi.last_connected_at, pi.created_at, pi.updated_at,
			       pi.external_account, pi.external_branch_id, pi.inbound_token_hash, pi.inbound_token_prefix,
			       pi.webhook_secret, pi.external_webhook_id, pi.last_synced_at, pi.last_error
			from pos_integrations pi
			join branches b on b.id = pi.branch_id
			""";

	private static final String TRANSACTION_SELECT = """
			select id, integration_id, invoice_code, external_id, table_code, paid_at, amount, customer_phone,
			       customer_name, source,
			       coalesce((select o.channel::text from outbound_messages o
			                 where o.pos_transaction_id = pos_transactions.id order by o.created_at desc limit 1),
			                survey_channel) as survey_channel,
			       case when survey_status in ('OPENED', 'RATED') then survey_status
			            else coalesce((select o.status::text from outbound_messages o
			                           where o.pos_transaction_id = pos_transactions.id
			                           order by o.created_at desc limit 1), survey_status) end as survey_status,
			       created_at, updated_at
			from pos_transactions
			""";

	private final Db db;

	public PosIntegrationRepository(Db db) {
		this.db = db;
	}

	public List<IntegrationRow> findByBranch(UUID branchId) {
		return db.list(db.service(), IntegrationRow.class,
				INTEGRATION_SELECT + " where pi.branch_id = ? order by pi.created_at", branchId);
	}

	public Optional<IntegrationRow> findById(UUID branchId, UUID integrationId) {
		return db.one(db.service(), IntegrationRow.class,
				INTEGRATION_SELECT + " where pi.id = ? and pi.branch_id = ?", integrationId, branchId);
	}

	public Optional<IntegrationRow> findByInboundTokenHash(String tokenHash) {
		return db.one(db.service(), IntegrationRow.class,
				INTEGRATION_SELECT + " where pi.inbound_token_hash = ? limit 1", tokenHash);
	}

	/** Các kết nối có API (KiotViet) còn hoạt động để job đồng bộ định kỳ. */
	public List<IntegrationRow> findSyncable(String provider) {
		return db.list(db.service(), IntegrationRow.class, INTEGRATION_SELECT + """
				 where pi.provider = ? and coalesce(pi.status, 'PENDING') <> 'DISABLED'
				   and pi.client_id is not null and pi.client_secret is not null and pi.external_account is not null
				 order by pi.last_synced_at nulls first
				""", provider);
	}

	public IntegrationRow insert(Map<String, Object> columns) {
		return db.insertReturning(db.service(), IntegrationRow.class, "pos_integrations", columns)
				.flatMap(row -> findById(row.branchId(), row.id()))
				.orElseThrow(() -> new IllegalStateException("Không tạo được kết nối POS."));
	}

	public void update(UUID integrationId, Map<String, Object> columns) {
		Map<String, Object> values = new LinkedHashMap<>(columns);
		values.put("updated_at", Instant.now());
		db.updateColumns(db.service(), "pos_integrations", values, "id = ?", integrationId);
	}

	public int delete(UUID branchId, UUID integrationId) {
		db.update(db.service(), "delete from pos_transactions where integration_id = ?", integrationId);
		return db.update(db.service(), "delete from pos_integrations where id = ? and branch_id = ?", integrationId,
				branchId);
	}

	/** Thêm mới hoặc cập nhật hoá đơn theo (integration_id, invoice_code); không ghi đè trạng thái khảo sát. */
	public int upsertTransaction(Map<String, Object> columns) {
		return db.upsert(db.service(), "pos_transactions", "integration_id, invoice_code", columns);
	}

	/** Ca làm việc của chi nhánh, để gán ca cho hoá đơn theo giờ thanh toán (E10.3). */
	public List<ShiftRow> findShifts(UUID branchId) {
		return db.list(db.service(), ShiftRow.class,
				"select id, branch_id, name, start_time, end_time from shifts where branch_id = ?", branchId);
	}

	/**
	 * Gán ca và thu ngân cho hoá đơn vừa lưu. Thu ngân = thành viên của cơ sở có mã nhân viên (D3-04) trùng mã
	 * nhân viên trên hoá đơn POS (không phân biệt hoa thường). Giá trị null thì giữ nguyên giá trị cũ.
	 */
	public void assignShiftAndCashier(UUID integrationId, String invoiceCode, UUID businessId, UUID shiftId,
			String cashierCode) {
		db.update(db.service(), """
				update pos_transactions
				set shift_id = coalesce(?::uuid, shift_id),
				    cashier_membership_id = coalesce((
				        select m.id from memberships m
				        where m.business_id = ? and m.deleted_at is null and ?::text is not null
				          and lower(m.staff_code) = lower(?::text)
				        order by m.created_at
				        limit 1), cashier_membership_id)
				where integration_id = ? and invoice_code = ?
				""", shiftId, businessId, cashierCode, cashierCode, integrationId, invoiceCode);
	}

	public Optional<Instant> findPaidAt(UUID integrationId, String invoiceCode) {
		return db.one(db.service(), TransactionRow.class,
				TRANSACTION_SELECT + " where integration_id = ? and invoice_code = ?", integrationId, invoiceCode)
				.map(TransactionRow::paidAt);
	}

	public Optional<TransactionRow> findTransaction(UUID integrationId, String invoiceCode) {
		return db.one(db.service(), TransactionRow.class,
				TRANSACTION_SELECT + " where integration_id = ? and invoice_code = ?", integrationId, invoiceCode);
	}

	public List<TransactionRow> findTransactions(UUID integrationId, int limit) {
		return db.list(db.service(), TransactionRow.class,
				TRANSACTION_SELECT + " where integration_id = ? order by paid_at desc limit ?", integrationId, limit);
	}

	public long countTransactions(UUID integrationId) {
		Long count = db.one(db.service(), CountRow.class,
				"select count(*) as total from pos_transactions where integration_id = ?", integrationId)
				.map(CountRow::total)
				.orElse(0L);
		return count == null ? 0 : count;
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record IntegrationRow(
			UUID id,
			@JsonProperty("branch_id") UUID branchId,
			@JsonProperty("business_id") UUID businessId,
			String provider,
			@JsonProperty("connection_name") String connectionName,
			@JsonProperty("client_id") String clientId,
			@JsonProperty("client_secret") String clientSecret,
			@JsonProperty("webhook_url") String webhookUrl,
			@JsonProperty("field_mapping") Map<String, Object> fieldMapping,
			String status,
			@JsonProperty("last_connected_at") Instant lastConnectedAt,
			@JsonProperty("created_at") Instant createdAt,
			@JsonProperty("updated_at") Instant updatedAt,
			@JsonProperty("external_account") String externalAccount,
			@JsonProperty("external_branch_id") String externalBranchId,
			@JsonProperty("inbound_token_hash") String inboundTokenHash,
			@JsonProperty("inbound_token_prefix") String inboundTokenPrefix,
			@JsonProperty("webhook_secret") String webhookSecret,
			@JsonProperty("external_webhook_id") String externalWebhookId,
			@JsonProperty("last_synced_at") Instant lastSyncedAt,
			@JsonProperty("last_error") String lastError) {
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record TransactionRow(
			UUID id,
			@JsonProperty("integration_id") UUID integrationId,
			@JsonProperty("invoice_code") String invoiceCode,
			@JsonProperty("external_id") String externalId,
			@JsonProperty("table_code") String tableCode,
			@JsonProperty("paid_at") Instant paidAt,
			long amount,
			@JsonProperty("customer_phone") String customerPhone,
			@JsonProperty("customer_name") String customerName,
			String source,
			@JsonProperty("survey_channel") String surveyChannel,
			@JsonProperty("survey_status") String surveyStatus,
			@JsonProperty("created_at") Instant createdAt,
			@JsonProperty("updated_at") Instant updatedAt) {
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record CountRow(Long total) {
	}

}
