package com.cxshield.backend.retention;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * SCRUM-304 (E9.3 / D4-10): DTO cho kịch bản chăm sóc khách hàng cũ tự động qua Zalo OA / SMS.
 */
public final class RetentionCampaignDtos {

	private RetentionCampaignDtos() {
	}

	public static final String TRIGGER_BIRTHDAY = "BIRTHDAY";
	public static final String TRIGGER_INACTIVE_30_DAYS = "INACTIVE_30_DAYS";
	public static final String TRIGGER_VOUCHER_EXPIRING_3_DAYS = "VOUCHER_EXPIRING_3_DAYS";

	public static final String CHANNEL_ZALO_OA = "ZALO_OA";
	public static final String CHANNEL_SMS = "SMS";

	public record RetentionCampaignDto(
			UUID id,
			UUID businessId,
			UUID branchId,
			String name,
			String triggerType,
			int triggerDays,
			String channel,
			String messageTemplate,
			UUID rewardId,
			String rewardLabel,
			boolean enabled,
			Instant lastRunAt,
			int lastSentCount,
			int totalSentCount,
			int pendingCount,
			int failedCount,
			String lastError,
			Instant createdAt,
			Instant updatedAt) {
	}

	public record RetentionCampaignListResponse(
			List<RetentionCampaignDto> items,
			int activeCount,
			int totalSentCount,
			boolean canManage) {
	}

	public record UpsertRetentionCampaignRequest(
			UUID branchId,
			String name,
			String triggerType,
			Integer triggerDays,
			String channel,
			String messageTemplate,
			UUID rewardId,
			String rewardLabel,
			Boolean enabled) {
	}

	public record EligibleCustomerPreviewDto(
			UUID customerId,
			String customerName,
			String customerPhone,
			String segment,
			String matchReason,
			String voucherCode,
			String renderedMessage) {
	}

	public record ExecuteCampaignResponse(
			UUID campaignId,
			String campaignName,
			String triggerType,
			String channel,
			boolean dryRun,
			int matchedCount,
			/** Số tin vừa đưa vào hàng gửi; kết quả gửi thật nằm ở pendingCount/totalSentCount/failedCount. */
			int sentCount,
			/** Khách bị bỏ qua vì đã nhận tin của kịch bản này gần đây hoặc không có mã ưu đãi để gửi. */
			int skippedCount,
			Instant executedAt,
			List<EligibleCustomerPreviewDto> recipients) {
	}
}
