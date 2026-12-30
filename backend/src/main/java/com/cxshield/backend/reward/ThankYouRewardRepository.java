package com.cxshield.backend.reward;

import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Repository;

import com.cxshield.backend.db.Db;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Truy cập các bảng customers, vouchers, rewards, businesses, outbound_messages cho luồng E9.1.
 */
@Repository
public class ThankYouRewardRepository {

	private final Db db;

	public ThankYouRewardRepository(Db db) {
		this.db = db;
	}

	public Optional<BusinessDelayRow> findBusiness(UUID businessId) {
		return db.one(db.service(), BusinessDelayRow.class,
				"select id, brand_name, thank_you_delay_minutes from businesses where id = ?", businessId);
	}

	public Optional<CustomerRow> findCustomerByPhone(UUID businessId, String phone) {
		return db.one(db.service(), CustomerRow.class,
				"select id, business_id, phone from customers where business_id = ? and phone = ? limit 1", businessId,
				phone);
	}

	public CustomerRow createCustomer(UUID businessId, String phone) {
		Map<String, Object> body = new LinkedHashMap<>();
		body.put("business_id", businessId);
		body.put("phone", phone);
		body.put("source", "M2_01_REWARD");
		body.put("consent_at", OffsetDateTime.now().toString());
		return db.insertReturning(db.service(), CustomerRow.class, "customers", body).orElseThrow();
	}

	public void touchCustomerVisit(UUID customerId) {
		db.update(db.service(), "update customers set last_visit_at = now() where id = ?", customerId);
	}

	public Optional<RewardRow> findDefaultReward(UUID businessId) {
		return db.one(db.service(), RewardRow.class,
				"select id, name, max_claims_per_phone, claim_window_days from rewards where business_id = ? "
						+ "order by created_at asc limit 1",
				businessId);
	}

	public Optional<RewardRow> findRewardById(UUID businessId, UUID rewardId) {
		return db.one(db.service(), RewardRow.class,
				"select id, name, max_claims_per_phone, claim_window_days from rewards "
						+ "where business_id = ? and id = ? limit 1",
				businessId, rewardId);
	}

	/** SCRUM-167 (E19.2): đếm voucher đã cấp cho SĐT trong cửa sổ tần suất để chặn claim vượt giới hạn. */
	public long countVouchersByPhoneInWindow(UUID businessId, String phone, OffsetDateTime since) {
		return db.one(db.service(), CountRow.class, """
				select count(*)::int as cnt from vouchers v
				join customers c on c.id = v.customer_id
				where c.business_id = ? and c.phone = ? and v.created_at >= ?
				""", businessId, phone, since).map(CountRow::cnt).orElse(0L);
	}

	public Optional<VoucherRow> findActiveVoucher(UUID customerId, UUID rewardId) {
		return db.one(db.service(), VoucherRow.class, """
				select id, code, reward_id, customer_id, status from vouchers
				where customer_id = ? and reward_id = ? and status = 'ACTIVE'
				limit 1
				""", customerId, rewardId);
	}

	public VoucherRow createVoucher(UUID customerId, UUID rewardId, String code) {
		Map<String, Object> body = new LinkedHashMap<>();
		body.put("code", code);
		body.put("reward_id", rewardId);
		body.put("customer_id", customerId);
		body.put("source", "REVIEW_REWARD");
		body.put("status", "ACTIVE");
		return db.insertReturning(db.service(), VoucherRow.class, "vouchers", body).orElseThrow();
	}

	// SCRUM-139 audit: tra cứu theo (business, code) — thu ngân cơ sở A không được đánh dấu
	// voucher thuộc cơ sở B dù biết mã.
	public Optional<VoucherRow> findVoucherByCode(UUID businessId, String code) {
		return db.one(db.service(), VoucherRow.class,
				"""
				select v.id, v.code, v.reward_id, v.customer_id, v.status
				from vouchers v join rewards r on r.id = v.reward_id
				where r.business_id = ? and v.code = ? limit 1
				""", businessId, code);
	}

	public VoucherRow markVoucherUsed(UUID voucherId) {
		// Chỉ đổi voucher còn ACTIVE; voucher đã dùng thì không có dòng nào được trả về.
		return db.one(db.service(), VoucherRow.class, """
				update vouchers set status = 'USED', updated_at = now()
				where id = ? and status = 'ACTIVE'
				returning id, code, reward_id, customer_id, status
				""", voucherId).orElse(null);
	}

	public Optional<OutboundMessageRow> findExistingMessage(UUID customerId, String channel, String content) {
		return db.one(db.service(), OutboundMessageRow.class, """
				select id, customer_id, channel, content, status, scheduled_at, sent_at, provider_msg_id
				from outbound_messages
				where customer_id = ? and channel = ? and content = ?
				order by created_at desc
				limit 1
				""", customerId, channel, content);
	}

	public Optional<OutboundMessageRow> findLatestVoucherMessage(UUID customerId, String channel, String voucherCode) {
		return db.one(db.service(), OutboundMessageRow.class, """
				select id, customer_id, channel, content, status, scheduled_at, sent_at, provider_msg_id
				from outbound_messages
				where customer_id = ? and channel = ? and content like '%' || ? || '%'
				order by created_at desc limit 1
				""", customerId, channel, voucherCode);
	}

	public OutboundMessageRow createOutboundMessage(UUID customerId, String channel, String content, String status,
			OffsetDateTime scheduledAt, OffsetDateTime sentAt, String providerMsgId, String errorMessage) {
		Map<String, Object> body = new LinkedHashMap<>();
		body.put("customer_id", customerId);
		body.put("channel", channel);
		body.put("template", "THANK_YOU_VOUCHER");
		body.put("content", content);
		body.put("status", status);
		body.put("scheduled_at", scheduledAt.toString());
		if (sentAt != null) {
			body.put("sent_at", sentAt.toString());
		}
		if (providerMsgId != null) {
			body.put("provider_msg_id", providerMsgId);
		}
		if (errorMessage != null) {
			body.put("error_message", errorMessage);
		}
		return db.insertReturning(db.service(), OutboundMessageRow.class, "outbound_messages", body).orElseThrow();
	}

	public List<DueMessageRow> findDuePendingMessages(OffsetDateTime now, int limit) {
		if (!db.isEnabled()) {
			return List.of();
		}
		return db.list(db.service(), DueMessageRow.class, """
				select o.id, o.customer_id, o.channel, o.content, o.status, o.scheduled_at,
				       (select json_build_object('phone', coalesce(nullif(c.phone, ''), nullif(c.phone_number, ''),
				         (select nullif(f.customer_phone, '') from feedbacks f
				            join survey_responses r on r.id = f.response_id
				            join survey_sessions s on s.id = r.session_id
				          where s.customer_id = c.id and f.consent_at is not null
				          order by f.created_at desc limit 1))) from customers c where c.id = o.customer_id) as customers
				from outbound_messages o
				where o.status = 'PENDING' and o.error_message is null and o.scheduled_at <= ?
				order by o.scheduled_at
				limit ?
				""", now, limit);
	}

	/**
	 * SCRUM-285: tin Zalo thất bại mà bật dự phòng SMS thì tạo một tin SMS cùng nội dung, gửi ngay. Chỉ tạo một lần
	 * cho mỗi tin gốc.
	 */
	public int createSmsFallback(UUID failedMessageId) {
		return db.update(db.service(), """
				insert into outbound_messages (customer_id, channel, template, content, status, scheduled_at,
				                               pos_transaction_id)
				select o.customer_id, 'SMS', o.template, o.content, 'PENDING', now(), o.pos_transaction_id
				from outbound_messages o
				where o.id = ? and o.channel = 'ZALO' and o.fallback_to_sms = true and o.status = 'FAILED'
				  and not exists (select 1 from outbound_messages s
				                  where s.channel = 'SMS' and s.customer_id = o.customer_id and s.content = o.content
				                    and s.created_at >= o.created_at)
				""", failedMessageId);
	}

	public void updateOutboundMessageStatus(UUID messageId, String status, OffsetDateTime sentAt, String providerMsgId,
			String errorMessage) {
		Map<String, Object> changes = new LinkedHashMap<>();
		changes.put("status", status);
		if (sentAt != null) {
			changes.put("sent_at", sentAt.toString());
		}
		if (providerMsgId != null) {
			changes.put("provider_msg_id", providerMsgId);
		}
		changes.put("error_message", errorMessage);
		db.updateColumns(db.service(), "outbound_messages", changes, "id = ? and status = 'PENDING'", messageId);
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record BusinessDelayRow(UUID id, @JsonProperty("brand_name") String brandName,
			@JsonProperty("thank_you_delay_minutes") Integer thankYouDelayMinutes) {
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record CustomerRow(UUID id, @JsonProperty("business_id") UUID businessId, String phone) {
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record RewardRow(UUID id, String name,
			@JsonProperty("max_claims_per_phone") Integer maxClaimsPerPhone,
			@JsonProperty("claim_window_days") Integer claimWindowDays) {

		public RewardRow(UUID id, String name) {
			this(id, name, 1, 30);
		}
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record CountRow(long cnt) {
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record VoucherRow(UUID id, String code, @JsonProperty("reward_id") UUID rewardId,
			@JsonProperty("customer_id") UUID customerId, String status) {
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record OutboundMessageRow(UUID id, @JsonProperty("customer_id") UUID customerId, String channel,
			String content, String status, @JsonProperty("scheduled_at") OffsetDateTime scheduledAt,
			@JsonProperty("sent_at") OffsetDateTime sentAt, @JsonProperty("provider_msg_id") String providerMsgId) {
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record DueMessageRow(UUID id, @JsonProperty("customer_id") UUID customerId, String channel, String content,
			String status, @JsonProperty("scheduled_at") OffsetDateTime scheduledAt, CustomerPhoneRef customers) {
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record CustomerPhoneRef(String phone) {
	}

}
