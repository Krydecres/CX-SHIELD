package com.cxshield.backend.billing;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Repository;

import com.cxshield.backend.db.Db;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Đọc gói, thuê bao, hồ sơ hoá đơn và thanh toán bằng token người dùng nên RLS giới hạn theo Chủ cơ sở.
 */
@Repository
public class BillingRepository {

	private static final String PLAN_SELECT = "select id, name, monthly_price, yearly_price, lifetime_price, max_branches, "
			+ "max_qr_codes, features, included_print_items from plans";
	private static final String PROFILE_SELECT = "select id, business_id, company_name, company_address, tax_code, "
			+ "billing_email, buyer_name from billing_profiles";

	private static final String INVOICE_SELECT = "select id, business_id, payment_id, invoice_number, company_name, "
			+ "company_address, tax_code, buyer_name, billing_email, subtotal, vat_rate, vat_amount, total_amount, "
			+ "issued_at, pdf_url, xml_url from invoices";

	private final Db db;

	public BillingRepository(Db db) {
		this.db = db;
	}

	public List<PlanRow> findActivePlans(String token) {
		return db.list(db.user(token), PlanRow.class, PLAN_SELECT + " where is_active = true order by monthly_price");
	}

	public Optional<PlanRow> findPlan(String token, UUID planId) {
		return db.one(db.user(token), PlanRow.class, PLAN_SELECT + " where id = ? and is_active = true", planId);
	}

	public Optional<SubscriptionRow> findCurrentSubscription(String token, UUID businessId) {
		return db.one(db.user(token), SubscriptionRow.class, """
				select s.id, s.plan_id, s.billing_cycle, s.status, s.start_date, s.end_date, s.auto_renew,
				       s.trial_end_date, s.grace_until,
				       (select json_build_object('name', p.name) from plans p where p.id = s.plan_id) as plans
				from subscriptions s
				where s.business_id = ? and s.status <> 'CANCELLED'
				order by s.created_at desc
				limit 1
				""", businessId);
	}

	public Optional<SubscriptionRow> updateSubscriptionAutoRenew(String token, UUID subscriptionId, boolean autoRenew) {
		return db.list(db.user(token), SubscriptionRow.class, """
				update subscriptions set auto_renew = ? where id = ?
				returning id, plan_id, billing_cycle, status, start_date, end_date, auto_renew, trial_end_date, grace_until
				""", autoRenew, subscriptionId)
			.stream()
			.findFirst();
	}

	public List<PaymentRow> findPaymentsByBusiness(String token, UUID businessId) {
		return db.list(db.user(token), PaymentRow.class, "select " + PaymentAdminRepository.PAYMENT_COLUMNS
				+ ", created_at, method from payments where business_id = ? order by created_at desc", businessId);
	}

	public List<InvoiceRow> findInvoicesByBusiness(String token, UUID businessId) {
		return db.list(db.user(token), InvoiceRow.class, INVOICE_SELECT + " where business_id = ? order by issued_at desc",
				businessId);
	}

	public Optional<InvoiceRow> findInvoiceById(String token, UUID invoiceId) {
		return db.one(db.user(token), InvoiceRow.class, INVOICE_SELECT + " where id = ?", invoiceId);
	}

	public Optional<InvoiceRow> findInvoiceByPaymentId(String token, UUID paymentId) {
		return db.one(db.user(token), InvoiceRow.class, INVOICE_SELECT + " where payment_id = ? limit 1", paymentId);
	}

	public Optional<InvoiceRow> insertInvoice(String token, Map<String, Object> values) {
		return db.insertReturning(db.user(token), InvoiceRow.class, "invoices", values);
	}

	public Optional<BillingProfileRow> findBillingProfile(String token, UUID businessId) {
		return db.one(db.user(token), BillingProfileRow.class, PROFILE_SELECT + " where business_id = ? limit 1", businessId);
	}

	public Optional<BillingProfileRow> insertBillingProfile(String token, Map<String, Object> values) {
		return db.insertReturning(db.user(token), BillingProfileRow.class, "billing_profiles", values);
	}

	public Optional<BillingProfileRow> updateBillingProfile(String token, UUID id, Map<String, Object> values) {
		return db.updateColumnsReturning(db.user(token), BillingProfileRow.class, "billing_profiles", values, "id = ?", id)
			.stream()
			.findFirst();
	}

	public Optional<PaymentRow> findPayment(String token, UUID businessId, String transactionCode) {
		return db.one(db.user(token), PaymentRow.class, "select " + PaymentAdminRepository.PAYMENT_COLUMNS
				+ " from payments where business_id = ? and transaction_code = ?", businessId, transactionCode);
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record PlanRow(UUID id, String name, @JsonProperty("monthly_price") Long monthlyPrice,
			@JsonProperty("yearly_price") Long yearlyPrice, @JsonProperty("lifetime_price") Long lifetimePrice,
			@JsonProperty("max_branches") Integer maxBranches, @JsonProperty("max_qr_codes") Integer maxQrCodes,
			List<String> features, @JsonProperty("included_print_items") String includedPrintItems) {

		public Long priceFor(BillingCycle cycle) {
			return switch (cycle) {
				case MONTHLY -> monthlyPrice;
				case YEARLY -> yearlyPrice;
				case LIFETIME -> lifetimePrice;
			};
		}

	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record SubscriptionRow(UUID id, @JsonProperty("plan_id") UUID planId,
			@JsonProperty("billing_cycle") BillingCycle billingCycle, String status,
			@JsonProperty("start_date") LocalDate startDate, @JsonProperty("end_date") LocalDate endDate,
			@JsonProperty("auto_renew") Boolean autoRenew,
			@JsonProperty("trial_end_date") LocalDate trialEndDate,
			@JsonProperty("grace_until") LocalDate graceUntil,
			PlanRef plans) {

		public SubscriptionRow(UUID id, UUID planId, BillingCycle billingCycle, String status, LocalDate startDate, LocalDate endDate, PlanRef plans) {
			this(id, planId, billingCycle, status, startDate, endDate, true, null, null, plans);
		}

		public String planName() {
			return plans == null ? null : plans.name();
		}

		public boolean isAutoRenew() {
			return autoRenew == null || autoRenew;
		}

	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record PlanRef(String name) {
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record BillingProfileRow(UUID id, @JsonProperty("business_id") UUID businessId,
			@JsonProperty("company_name") String companyName, @JsonProperty("company_address") String companyAddress,
			@JsonProperty("tax_code") String taxCode, @JsonProperty("billing_email") String billingEmail,
			@JsonProperty("buyer_name") String buyerName) {
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record PaymentRow(UUID id, @JsonProperty("business_id") UUID businessId, @JsonProperty("plan_id") UUID planId,
			@JsonProperty("billing_cycle") BillingCycle billingCycle, @JsonProperty("transaction_code") String transactionCode,
			long amount, String status, @JsonProperty("gateway_response_code") String gatewayResponseCode,
			@JsonProperty("paid_at") OffsetDateTime paidAt, @JsonProperty("created_at") OffsetDateTime createdAt,
			String method, PlanRef plans) {

		public PaymentRow(UUID id, UUID businessId, UUID planId, BillingCycle billingCycle, String transactionCode,
				long amount, String status, String gatewayResponseCode, OffsetDateTime paidAt) {
			this(id, businessId, planId, billingCycle, transactionCode, amount, status, gatewayResponseCode, paidAt,
					paidAt != null ? paidAt : OffsetDateTime.now(), "VNPAY", null);
		}

		public String planName() {
			return plans == null ? null : plans.name();
		}

	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record InvoiceRow(UUID id, @JsonProperty("business_id") UUID businessId,
			@JsonProperty("payment_id") UUID paymentId, @JsonProperty("invoice_number") String invoiceNumber,
			@JsonProperty("company_name") String companyName, @JsonProperty("company_address") String companyAddress,
			@JsonProperty("tax_code") String taxCode, @JsonProperty("buyer_name") String buyerName,
			@JsonProperty("billing_email") String billingEmail, long subtotal,
			@JsonProperty("vat_rate") double vatRate, @JsonProperty("vat_amount") long vatAmount,
			@JsonProperty("total_amount") long totalAmount, @JsonProperty("issued_at") OffsetDateTime issuedAt,
			@JsonProperty("pdf_url") String pdfUrl, @JsonProperty("xml_url") String xmlUrl) {

		public InvoiceRow(UUID id, UUID businessId, UUID paymentId, String invoiceNumber,
				String companyName, String companyAddress, String taxCode, String buyerName,
				String billingEmail, long subtotal, double vatRate, long vatAmount,
				long totalAmount, OffsetDateTime issuedAt) {
			this(id, businessId, paymentId, invoiceNumber, companyName, companyAddress, taxCode, buyerName,
					billingEmail, subtotal, vatRate, vatAmount, totalAmount, issuedAt, null, null);
		}
	}

}
