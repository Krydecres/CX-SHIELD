package com.cxshield.backend.reward;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.stereotype.Service;

import com.cxshield.backend.common.ApiException;
import com.cxshield.backend.reward.RewardRepository.RewardRow;
import com.cxshield.backend.reward.dto.RewardDtos.FrequencyLimitResponse;
import com.cxshield.backend.reward.dto.RewardDtos.RewardResponse;
import com.cxshield.backend.reward.dto.RewardDtos.SaveRewardRequest;
import com.cxshield.backend.reward.dto.RewardDtos.UpdateFrequencyLimitRequest;
import com.cxshield.backend.db.DatabaseException;

@Service
public class RewardService {

	private final RewardRepository rewardRepository;

	public RewardService(RewardRepository rewardRepository) {
		this.rewardRepository = rewardRepository;
	}

	public List<RewardResponse> list(String token, UUID businessId) {
		return rewardRepository.findByBusiness(token, businessId).stream().map(RewardService::toResponse).toList();
	}

	public RewardResponse create(String token, UUID businessId, SaveRewardRequest request) {
		if (!rewardRepository.findByBusiness(token, businessId).isEmpty()) {
			throw alreadyConfigured();
		}
		Map<String, Object> values = values(request);
		values.put("business_id", businessId);
		RewardRow created;
		try {
			created = rewardRepository.insert(token, values)
				.orElseThrow(() -> ApiException.forbidden("Bạn không có quyền cấu hình quà cho cơ sở này."));
		}
		catch (DatabaseException ex) {
			if (ex.isUniqueViolation()) {
				throw alreadyConfigured();
			}
			throw ex;
		}
		return toResponse(created);
	}

	public RewardResponse update(String token, UUID businessId, UUID rewardId, SaveRewardRequest request) {
		RewardRow updated = rewardRepository.update(token, businessId, rewardId, values(request))
			.orElseThrow(() -> ApiException.notFound("REWARD_NOT_FOUND", "Không tìm thấy quà tri ân hoặc bạn không có quyền truy cập."));
		return toResponse(updated);
	}

	/** SCRUM-167 (E19.2): đọc giới hạn tần suất hiện tại (mặc định 1 lần / 30 ngày nếu chưa cấu hình quà). */
	public FrequencyLimitResponse getFrequencyLimit(String token, UUID businessId) {
		return rewardRepository.findByBusiness(token, businessId).stream()
			.findFirst()
			.map(row -> new FrequencyLimitResponse(businessId, row.id(), maxClaimsOrDefault(row), windowDaysOrDefault(row)))
			.orElseGet(() -> new FrequencyLimitResponse(businessId, null, 1, 30));
	}

	/** SCRUM-167 (E19.2): cập nhật giới hạn tần suất cho cấu hình quà duy nhất của cơ sở. */
	public FrequencyLimitResponse updateFrequencyLimit(String token, UUID businessId,
			UpdateFrequencyLimitRequest request) {
		RewardRow reward = rewardRepository.findByBusiness(token, businessId).stream()
			.findFirst()
			.orElseThrow(() -> ApiException.notFound("REWARD_NOT_CONFIGURED",
					"Cơ sở chưa cấu hình quà tri ân. Hãy cấu hình quà trước khi đặt giới hạn tần suất."));
		Map<String, Object> values = new LinkedHashMap<>();
		values.put("max_claims_per_phone", request.maxClaimsPerPhone());
		values.put("claim_window_days", request.claimWindowDays());
		RewardRow updated = rewardRepository.updateFrequencySettings(token, businessId, reward.id(), values)
			.orElseThrow(() -> ApiException.notFound("REWARD_NOT_FOUND",
					"Không tìm thấy quà tri ân hoặc bạn không có quyền truy cập."));
		return new FrequencyLimitResponse(businessId, updated.id(), maxClaimsOrDefault(updated), windowDaysOrDefault(updated));
	}

	private static int maxClaimsOrDefault(RewardRow row) {
		return row.maxClaimsPerPhone() != null && row.maxClaimsPerPhone() >= 1 ? row.maxClaimsPerPhone() : 1;
	}

	private static int windowDaysOrDefault(RewardRow row) {
		return row.claimWindowDays() != null && row.claimWindowDays() >= 1 ? row.claimWindowDays() : 30;
	}

	private static Map<String, Object> values(SaveRewardRequest request) {
		RewardType type = RewardType.parse(request.type());
		type.validateValue(request.value());
		Map<String, Object> values = new LinkedHashMap<>();
		values.put("name", request.name().trim());
		values.put("type", type.name());
		values.put("value", request.value());
		values.put("quantity_limit", request.quantityLimit());
		if (request.expiresAt() != null && request.expiresAt().isBefore(java.time.OffsetDateTime.now())) {
			throw com.cxshield.backend.common.ApiException.badRequest("VALIDATION_ERROR",
					"Ngày hết hạn không được ở trong quá khứ.");
		}
		values.put("expires_at", request.expiresAt());
		values.put("conditions", trimmedOrNull(request.conditions()));
		values.put("points_cost", request.pointsCost() == null ? 0 : request.pointsCost());
		values.put("max_claims_per_phone", positiveOrDefault(request.maxClaimsPerPhone(), 1));
		values.put("claim_window_days", positiveOrDefault(request.claimWindowDays(), 30));
		return values;
	}

	private static int positiveOrDefault(Integer value, int fallback) {
		if (value == null) {
			return fallback;
		}
		if (value < 1) {
			throw ApiException.badRequest("VALIDATION_ERROR", "Giới hạn tần suất phải từ 1 trở lên.");
		}
		return value;
	}

	private static ApiException alreadyConfigured() {
		return ApiException.conflict("REWARD_ALREADY_CONFIGURED", "Mỗi cơ sở chỉ được cấu hình một quà tri ân.");
	}

	private static String trimmedOrNull(String value) {
		return value == null || value.isBlank() ? null : value.trim();
	}

	private static RewardResponse toResponse(RewardRow row) {
		return new RewardResponse(row.id(), row.businessId(), row.name(), row.type(), row.value(), row.quantityLimit(),
				row.expiresAt(), row.conditions(), row.pointsCost() == null ? 0 : row.pointsCost(), row.createdAt(),
				row.updatedAt(), maxClaimsOrDefault(row), windowDaysOrDefault(row));
	}

}
