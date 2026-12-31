package com.cxshield.backend.review.autoreply;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * SCRUM-292 (E12.3 / D4-08): DTO cho quy tắc tự động phản hồi đánh giá 5 sao không lời nhắn (Rating-only).
 */
public final class AutoReplyDtos {

	private AutoReplyDtos() {
	}

	public record AutoReplyRuleResponse(
			UUID id,
			UUID businessId,
			UUID branchId,
			boolean enabled,
			int targetRating,
			boolean ratingOnly,
			int minDelayMinutes,
			int maxDelayMinutes,
			List<UUID> templateIds,
			Instant updatedAt) {
	}

	public record SaveAutoReplyRuleRequest(
			Boolean enabled,
			Integer minDelayMinutes,
			Integer maxDelayMinutes,
			List<UUID> templateIds) {
	}

	public record AutoReplyTemplateOption(
			UUID id,
			String content,
			String usage) {
	}

	public record AutoReplyExecutionItem(
			UUID reviewId,
			String reviewerName,
			UUID templateId,
			String chosenReply,
			int delayMinutes,
			Instant scheduledFor,
			String status) {
	}

	public record AutoReplyRunResult(
			int scanned,
			int eligible,
			int scheduled,
			int replied,
			List<AutoReplyExecutionItem> items) {
	}
}
