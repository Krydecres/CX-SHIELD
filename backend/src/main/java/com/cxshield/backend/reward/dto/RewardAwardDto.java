package com.cxshield.backend.reward.dto;

import java.time.OffsetDateTime;
import java.util.UUID;

public record RewardAwardDto(UUID rewardId, String name, String type, long value, String conditions,
		OffsetDateTime expiresAt, String voucherCode) {
}
