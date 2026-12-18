package com.cxshield.backend.retention;

import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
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
import com.cxshield.backend.db.DatabaseException;
import com.cxshield.backend.db.Db;
import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/**
 * SCRUM-304 (E9.3 / D4-10): Kho dữ liệu bảng retention_campaigns và khách hàng đủ điều kiện chăm sóc.
 * Hỗ trợ fallback in-memory trong chế độ SmokeTestMode / unit test.
 */
@Repository
public class RetentionCampaignRepository {

	private final Db db;
	private final boolean smokeMode;

	private final Map<UUID, CampaignRow> campaignStore = new ConcurrentHashMap<>();
	private final Map<UUID, List<CustomerCandidateRow>> candidateStore = new ConcurrentHashMap<>();

	public RetentionCampaignRepository() {
		this(null, true);
	}

	@Autowired
	public RetentionCampaignRepository(Db db, @Autowired(required = false) SmokeTestMode smokeTestMode) {
		this(db, smokeTestMode != null && smokeTestMode.isEnabled());
	}

	RetentionCampaignRepository(Db db, boolean smokeMode) {
		this.db = db;
		this.smokeMode = smokeMode || db == null || !db.isEnabled();
	}

	public List<CampaignRow> findByBusiness(UUID businessId, UUID branchId) {
		if (businessId == null) {
			return List.of();
		}
		if (smokeMode) {
			ensureDefaultSmokeCampaigns(businessId);
			return campaignStore.values().stream()
					.filter(c -> businessId.equals(c.businessId()))
					.filter(c -> branchId == null || c.branchId() == null || branchId.equals(c.branchId()))
					.sorted(Comparator.comparing(CampaignRow::createdAt, Comparator.nullsLast(Comparator.naturalOrder())))
					.toList();
		}
		try {
			if (branchId != null) {
				return db.list(db.service(), CampaignRow.class, """
						select id, business_id, branch_id, name, trigger_type, trigger_days, channel,
						       message_template, reward_id, reward_label, is_enabled, last_run_at,
						       last_sent_count, total_sent_count, created_by, created_at, updated_at
						from retention_campaigns
						where business_id = ? and (branch_id is null or branch_id = ?)
						order by created_at asc
						""", businessId, branchId);
			}
			return db.list(db.service(), CampaignRow.class, """
					select id, business_id, branch_id, name, trigger_type, trigger_days, channel,
					       message_template, reward_id, reward_label, is_enabled, last_run_at,
					       last_sent_count, total_sent_count, created_by, created_at, updated_at
					from retention_campaigns
					where business_id = ?
					order by created_at asc
					""", businessId);
		} catch (DatabaseException ex) {
			return List.of();
		}
	}

	public Optional<CampaignRow> findById(UUID businessId, UUID campaignId) {
		if (businessId == null || campaignId == null) {
			return Optional.empty();
		}
		if (smokeMode) {
			ensureDefaultSmokeCampaigns(businessId);
			CampaignRow row = campaignStore.get(campaignId);
			return row != null && businessId.equals(row.businessId()) ? Optional.of(row) : Optional.empty();
		}
		try {
			return db.one(db.service(), CampaignRow.class, """
					select id, business_id, branch_id, name, trigger_type, trigger_days, channel,
					       message_template, reward_id, reward_label, is_enabled, last_run_at,
					       last_sent_count, total_sent_count, created_by, created_at, updated_at
					from retention_campaigns
					where business_id = ? and id = ?
					limit 1
					""", businessId, campaignId);
		} catch (DatabaseException ex) {
			return Optional.empty();
		}
	}

	public CampaignRow insert(CampaignRow row) {
		Instant now = Instant.now();
		UUID id = row.id() != null ? row.id() : UUID.randomUUID();
		CampaignRow saved = new CampaignRow(
				id,
				row.businessId(),
				row.branchId(),
				row.name(),
				row.triggerType(),
				row.triggerDays(),
				row.channel(),
				row.messageTemplate(),
				row.rewardId(),
				row.rewardLabel(),
				row.isEnabled(),
				row.lastRunAt(),
				row.lastSentCount(),
				row.totalSentCount(),
				row.createdBy(),
				now,
				now);
		if (smokeMode) {
			campaignStore.put(id, saved);
			return saved;
		}
		return db.one(db.service(), CampaignRow.class, """
				insert into retention_campaigns (
				    id, business_id, branch_id, name, trigger_type, trigger_days, channel,
				    message_template, reward_id, reward_label, is_enabled, last_run_at,
				    last_sent_count, total_sent_count, created_by, created_at, updated_at
				) values (?, ?, ?, ?, ?::trigger_type, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
				returning id, business_id, branch_id, name, trigger_type, trigger_days, channel,
				          message_template, reward_id, reward_label, is_enabled, last_run_at,
				          last_sent_count, total_sent_count, created_by, created_at, updated_at
				""",
				saved.id(), saved.businessId(), saved.branchId(), saved.name(), saved.triggerType(),
				saved.triggerDays(), saved.channel(), saved.messageTemplate(), saved.rewardId(),
				saved.rewardLabel(), saved.isEnabled(), saved.lastRunAt(), saved.lastSentCount(),
				saved.totalSentCount(), saved.createdBy(), saved.createdAt(), saved.updatedAt())
				.orElse(saved);
	}

	public Optional<CampaignRow> update(CampaignRow row) {
		Instant now = Instant.now();
		if (smokeMode) {
			CampaignRow existing = campaignStore.get(row.id());
			if (existing == null || !row.businessId().equals(existing.businessId())) {
				return Optional.empty();
			}
			CampaignRow updated = new CampaignRow(
					existing.id(),
					existing.businessId(),
					row.branchId(),
					row.name(),
					row.triggerType(),
					row.triggerDays(),
					row.channel(),
					row.messageTemplate(),
					row.rewardId(),
					row.rewardLabel(),
					row.isEnabled(),
					existing.lastRunAt(),
					existing.lastSentCount(),
					existing.totalSentCount(),
					existing.createdBy(),
					existing.createdAt(),
					now);
			campaignStore.put(updated.id(), updated);
			return Optional.of(updated);
		}
		return db.one(db.service(), CampaignRow.class, """
				update retention_campaigns
				set branch_id = ?,
				    name = ?,
				    trigger_type = ?::trigger_type,
				    trigger_days = ?,
				    channel = ?,
				    message_template = ?,
				    reward_id = ?,
				    reward_label = ?,
				    is_enabled = ?,
				    updated_at = ?
				where id = ? and business_id = ?
				returning id, business_id, branch_id, name, trigger_type, trigger_days, channel,
				          message_template, reward_id, reward_label, is_enabled, last_run_at,
				          last_sent_count, total_sent_count, created_by, created_at, updated_at
				""",
				row.branchId(), row.name(), row.triggerType(), row.triggerDays(), row.channel(),
				row.messageTemplate(), row.rewardId(), row.rewardLabel(), row.isEnabled(), now,
				row.id(), row.businessId());
	}

	public boolean delete(UUID businessId, UUID campaignId) {
		if (businessId == null || campaignId == null) {
			return false;
		}
		if (smokeMode) {
			CampaignRow existing = campaignStore.get(campaignId);
			if (existing == null || !businessId.equals(existing.businessId())) {
				return false;
			}
			campaignStore.remove(campaignId);
			return true;
		}
		int deleted = db.update(db.service(),
				"delete from retention_campaigns where id = ? and business_id = ?",
				campaignId, businessId);
		return deleted > 0;
	}

	public Optional<CampaignRow> recordExecution(UUID businessId, UUID campaignId, int sentCount, Instant executedAt) {
		if (smokeMode) {
			CampaignRow existing = campaignStore.get(campaignId);
			if (existing == null || !businessId.equals(existing.businessId())) {
				return Optional.empty();
			}
			CampaignRow updated = new CampaignRow(
					existing.id(),
					existing.businessId(),
					existing.branchId(),
					existing.name(),
					existing.triggerType(),
					existing.triggerDays(),
					existing.channel(),
					existing.messageTemplate(),
					existing.rewardId(),
					existing.rewardLabel(),
					existing.isEnabled(),
					executedAt,
					sentCount,
					existing.totalSentCount() + sentCount,
					existing.createdBy(),
					existing.createdAt(),
					executedAt);
			campaignStore.put(updated.id(), updated);
			return Optional.of(updated);
		}
		return db.one(db.service(), CampaignRow.class, """
				update retention_campaigns
				set last_run_at = ?,
				    last_sent_count = ?,
				    total_sent_count = total_sent_count + ?,
				    updated_at = ?
				where id = ? and business_id = ?
				returning id, business_id, branch_id, name, trigger_type, trigger_days, channel,
				          message_template, reward_id, reward_label, is_enabled, last_run_at,
				          last_sent_count, total_sent_count, created_by, created_at, updated_at
				""", executedAt, sentCount, sentCount, executedAt, campaignId, businessId);
	}

	/**
	 * Nạp danh sách khách hàng ứng viên từ customer_segments (và fallback smoke data khi test).
	 */
	public List<CustomerCandidateRow> findCustomerCandidates(UUID businessId, UUID branchId) {
		if (businessId == null) {
			return List.of();
		}
		if (smokeMode) {
			return candidateStore.computeIfAbsent(businessId, id -> buildDefaultSmokeCandidates(branchId));
		}
		List<CustomerCandidateRow> rows = new ArrayList<>();
		try {
			List<CustomerCandidateRow> fromSegments = branchId != null
					? db.list(db.service(), CustomerCandidateRow.class, """
							select coalesce(customer_id, id) as customer_id,
							       coalesce(customer_name, 'Khách hàng') as customer_name,
							       customer_phone,
							       coalesce(segment, 'PROMOTERS') as segment,
							       last_interaction_at,
							       null::date as birthday,
							       null::text as voucher_code,
							       null::timestamptz as voucher_expires_at
							from customer_segments
							where business_id = ? and branch_id = ?
							order by last_interaction_at desc nulls last
							limit 500
							""", businessId, branchId)
					: db.list(db.service(), CustomerCandidateRow.class, """
							select coalesce(customer_id, id) as customer_id,
							       coalesce(customer_name, 'Khách hàng') as customer_name,
							       customer_phone,
							       coalesce(segment, 'PROMOTERS') as segment,
							       last_interaction_at,
							       null::date as birthday,
							       null::text as voucher_code,
							       null::timestamptz as voucher_expires_at
							from customer_segments
							where business_id = ?
							order by last_interaction_at desc nulls last
							limit 500
							""", businessId);
			rows.addAll(fromSegments);
		} catch (DatabaseException ignored) {
			// Bảng customer_segments có thể chưa có đủ dữ liệu ở môi trường mới
		}
		return rows;
	}

	/** Dùng cho unit test nạp dữ liệu ứng viên tùy chỉnh. */
	void seedCandidatesForTest(UUID businessId, List<CustomerCandidateRow> candidates) {
		candidateStore.put(businessId, new ArrayList<>(candidates));
	}

	/** Dùng cho unit test xóa sạch store. */
	void clearForTest() {
		campaignStore.clear();
		candidateStore.clear();
	}

	private void ensureDefaultSmokeCampaigns(UUID businessId) {
		boolean hasAny = campaignStore.values().stream().anyMatch(c -> businessId.equals(c.businessId()));
		if (hasAny) {
			return;
		}
		Instant now = Instant.now();
		Map<String, CampaignRow> defaults = new LinkedHashMap<>();
		UUID id1 = UUID.nameUUIDFromBytes((businessId + ":birthday").getBytes());
		UUID id2 = UUID.nameUUIDFromBytes((businessId + ":inactive30").getBytes());
		UUID id3 = UUID.nameUUIDFromBytes((businessId + ":voucher3").getBytes());
		defaults.put("1", new CampaignRow(
				id1, businessId, null,
				"Chúc mừng sinh nhật khách thân thiết",
				RetentionCampaignDtos.TRIGGER_BIRTHDAY,
				0,
				RetentionCampaignDtos.CHANNEL_ZALO_OA,
				"Chúc mừng sinh nhật {customer_name}! {brand_name} tặng bạn mã {voucher_code} ưu đãi đặc biệt trong tuần sinh nhật.",
				null, "Voucher sinh nhật giảm 20%", true,
				now.minus(1, ChronoUnit.DAYS), 4, 28, null, now.minus(10, ChronoUnit.DAYS), now));
		defaults.put("2", new CampaignRow(
				id2, businessId, null,
				"Gửi voucher quay lại sau 30 ngày chưa ghé",
				RetentionCampaignDtos.TRIGGER_INACTIVE_30_DAYS,
				30,
				RetentionCampaignDtos.CHANNEL_SMS,
				"Lâu rồi chưa gặp {customer_name}! Quay lại {brand_name} dùng mã {voucher_code} để nhận ưu đãi chào mừng trở lại nhé.",
				null, "Giảm 50.000đ cho lần quay lại", true,
				now.minus(2, ChronoUnit.DAYS), 6, 41, null, now.minus(8, ChronoUnit.DAYS), now));
		defaults.put("3", new CampaignRow(
				id3, businessId, null,
				"Nhắc voucher sắp hết hạn trước 3 ngày",
				RetentionCampaignDtos.TRIGGER_VOUCHER_EXPIRING_3_DAYS,
				3,
				RetentionCampaignDtos.CHANNEL_ZALO_OA,
				"Chào {customer_name}, mã ưu đãi {voucher_code} tại {brand_name} sẽ hết hạn vào {expiry_date}. Ghé dùng ngay kẻo lỡ nhé!",
				null, "Nhắc hạn voucher tự động", true,
				now.minus(1, ChronoUnit.DAYS), 3, 19, null, now.minus(5, ChronoUnit.DAYS), now));
		defaults.values().forEach(c -> campaignStore.putIfAbsent(c.id(), c));
	}

	private static List<CustomerCandidateRow> buildDefaultSmokeCandidates(UUID branchId) {
		Instant now = Instant.now();
		LocalDate today = LocalDate.now();
		return List.of(
				new CustomerCandidateRow(
						UUID.randomUUID(), "Nguyễn Minh Anh", "0905111222", "PROMOTERS",
						now.minus(12, ChronoUnit.DAYS), today, "BDAY-2026", now.plus(7, ChronoUnit.DAYS)),
				new CustomerCandidateRow(
						UUID.randomUUID(), "Trần Quốc Bảo", "0912333444", "PROMOTERS",
						now.minus(38, ChronoUnit.DAYS), today.plusDays(45), "COMEBACK-50K", now.plus(14, ChronoUnit.DAYS)),
				new CustomerCandidateRow(
						UUID.randomUUID(), "Lê Thu Hà", "0988555666", "DETRACTORS",
						now.minus(42, ChronoUnit.DAYS), today.plusDays(90), "CARE-30K", now.plus(2, ChronoUnit.DAYS)),
				new CustomerCandidateRow(
						UUID.randomUUID(), "Phạm Hoàng Nam", "0977888999", "PROMOTERS",
						now.minus(5, ChronoUnit.DAYS), today.plusDays(20), "VIP-15PCT", now.plus(2, ChronoUnit.DAYS))
		);
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record CampaignRow(
			UUID id,
			@JsonAlias("business_id") UUID businessId,
			@JsonAlias("branch_id") UUID branchId,
			String name,
			@JsonAlias("trigger_type") String triggerType,
			@JsonAlias("trigger_days") int triggerDays,
			String channel,
			@JsonAlias("message_template") String messageTemplate,
			@JsonAlias("reward_id") UUID rewardId,
			@JsonAlias("reward_label") String rewardLabel,
			@JsonAlias("is_enabled") boolean isEnabled,
			@JsonAlias("last_run_at") Instant lastRunAt,
			@JsonAlias("last_sent_count") int lastSentCount,
			@JsonAlias("total_sent_count") int totalSentCount,
			@JsonAlias("created_by") UUID createdBy,
			@JsonAlias("created_at") Instant createdAt,
			@JsonAlias("updated_at") Instant updatedAt) {
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record CustomerCandidateRow(
			@JsonAlias("customer_id") UUID customerId,
			@JsonAlias("customer_name") String customerName,
			@JsonAlias("customer_phone") String customerPhone,
			String segment,
			@JsonAlias("last_interaction_at") Instant lastInteractionAt,
			LocalDate birthday,
			@JsonAlias("voucher_code") String voucherCode,
			@JsonAlias("voucher_expires_at") Instant voucherExpiresAt) {
	}
}
