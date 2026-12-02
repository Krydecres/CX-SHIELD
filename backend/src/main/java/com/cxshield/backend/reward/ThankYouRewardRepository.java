package com.cxshield.backend.reward;

import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Repository;

import com.cxshield.backend.supabase.SupabaseAdminClient;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Truy cập các bảng customers, vouchers, rewards, businesses, outbound_messages cho luồng E9.1.
 */
@Repository
public class ThankYouRewardRepository {

	private static final ParameterizedTypeReference<List<CustomerRow>> CUSTOMER_ROWS = new ParameterizedTypeReference<>() {
	};
	private static final ParameterizedTypeReference<List<VoucherRow>> VOUCHER_ROWS = new ParameterizedTypeReference<>() {
	};
	private static final ParameterizedTypeReference<List<RewardRow>> REWARD_ROWS = new ParameterizedTypeReference<>() {
	};
	private static final ParameterizedTypeReference<List<BusinessDelayRow>> BUSINESS_ROWS = new ParameterizedTypeReference<>() {
	};
	private static final ParameterizedTypeReference<List<OutboundMessageRow>> MESSAGE_ROWS = new ParameterizedTypeReference<>() {
	};
	private static final ParameterizedTypeReference<List<DueMessageRow>> DUE_MESSAGE_ROWS = new ParameterizedTypeReference<>() {
	};

	private final SupabaseAdminClient supabaseAdmin;

	public ThankYouRewardRepository(SupabaseAdminClient supabaseAdmin) {
		this.supabaseAdmin = supabaseAdmin;
	}

	public Optional<BusinessDelayRow> findBusiness(UUID businessId) {
		return supabaseAdmin
			.select("businesses",
					Map.of("select", "id,brand_name,thank_you_delay_minutes", "id", "eq." + businessId),
					BUSINESS_ROWS)
			.stream()
			.findFirst();
	}

	public Optional<CustomerRow> findCustomerByPhone(UUID businessId, String phone) {
		return supabaseAdmin
			.select("customers", Map.of("select", "id,business_id,phone", "business_id", "eq." + businessId,
					"phone", "eq." + phone), CUSTOMER_ROWS)
			.stream()
			.findFirst();
	}

	public CustomerRow createCustomer(UUID businessId, String phone) {
		Map<String, Object> body = new LinkedHashMap<>();
		body.put("business_id", businessId);
		body.put("phone", phone);
		body.put("source", "M2_01_REWARD");
		body.put("consent_at", OffsetDateTime.now().toString());
		return supabaseAdmin.insert("customers", body, CUSTOMER_ROWS).getFirst();
	}

	public void touchCustomerVisit(UUID customerId) {
		supabaseAdmin.update("customers", Map.of("id", "eq." + customerId),
				Map.of("last_visit_at", OffsetDateTime.now().toString()));
	}

	public Optional<RewardRow> findDefaultReward(UUID businessId) {
		return supabaseAdmin
			.select("rewards", Map.of("select", "id,name", "business_id", "eq." + businessId, "limit", "1"),
					REWARD_ROWS)
			.stream()
			.findFirst();
	}

	public Optional<VoucherRow> findActiveVoucher(UUID customerId, UUID rewardId) {
		return supabaseAdmin
			.select("vouchers",
					Map.of("select", "id,code,reward_id,customer_id,status", "customer_id", "eq." + customerId,
							"reward_id", "eq." + rewardId, "status", "eq.ACTIVE", "limit", "1"),
					VOUCHER_ROWS)
			.stream()
			.findFirst();
	}

	public VoucherRow createVoucher(UUID customerId, UUID rewardId, String code) {
		Map<String, Object> body = new LinkedHashMap<>();
		body.put("code", code);
		body.put("reward_id", rewardId);
		body.put("customer_id", customerId);
		body.put("source", "REVIEW_REWARD");
		body.put("status", "ACTIVE");
		return supabaseAdmin.insert("vouchers", body, VOUCHER_ROWS).getFirst();
	}

	public Optional<VoucherRow> findVoucherByCode(String code) {
		return supabaseAdmin
			.select("vouchers",
					Map.of("select", "id,code,reward_id,customer_id,status", "code", "eq." + code, "limit", "1"),
					VOUCHER_ROWS)
			.stream()
			.findFirst();
	}

	public VoucherRow markVoucherUsed(UUID voucherId) {
		String usedAt = OffsetDateTime.now().toString();
		Map<String, Object> body = new LinkedHashMap<>();
		body.put("status", "USED");
		body.put("used_at", usedAt);
		supabaseAdmin.update("vouchers", Map.of("id", "eq." + voucherId, "status", "eq.ACTIVE"), body);
		return supabaseAdmin
			.select("vouchers",
					Map.of("select", "id,code,reward_id,customer_id,status", "id", "eq." + voucherId, "used_at",
							"eq." + usedAt, "limit", "1"),
					VOUCHER_ROWS)
			.stream()
			.findFirst()
			.orElse(null);
	}

	public Optional<OutboundMessageRow> findExistingMessage(UUID customerId, String channel, String content) {
		return supabaseAdmin
			.select("outbound_messages",
					Map.of("select", "id,customer_id,channel,content,status,scheduled_at,sent_at,provider_msg_id",
							"customer_id", "eq." + customerId, "channel", "eq." + channel, "content", "eq." + content,
							"order", "created_at.desc", "limit", "1"),
					MESSAGE_ROWS)
			.stream()
			.findFirst();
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
		return supabaseAdmin.insert("outbound_messages", body, MESSAGE_ROWS).getFirst();
	}

	public List<DueMessageRow> findDuePendingMessages(OffsetDateTime now, int limit) {
		if (!supabaseAdmin.isEnabled()) {
			return List.of();
		}
		return supabaseAdmin.select("outbound_messages",
				Map.of("select", "id,customer_id,channel,content,status,scheduled_at,customers(phone)", "status",
						"eq.PENDING", "error_message", "is.null", "scheduled_at", "lte." + now.toString(), "order",
						"scheduled_at.asc", "limit", String.valueOf(limit)),
				DUE_MESSAGE_ROWS);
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
		supabaseAdmin.update("outbound_messages", Map.of("id", "eq." + messageId, "status", "eq.PENDING"), changes);
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record BusinessDelayRow(UUID id, @JsonProperty("brand_name") String brandName,
			@JsonProperty("thank_you_delay_minutes") Integer thankYouDelayMinutes) {
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record CustomerRow(UUID id, @JsonProperty("business_id") UUID businessId, String phone) {
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record RewardRow(UUID id, String name) {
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
