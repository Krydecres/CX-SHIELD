package com.cxshield.backend.reward;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.stereotype.Service;

import com.cxshield.backend.common.ApiException;
import com.cxshield.backend.reward.RewardRepository.RewardRow;
import com.cxshield.backend.reward.dto.RewardDtos.RewardResponse;
import com.cxshield.backend.reward.dto.RewardDtos.SaveRewardRequest;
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
		return values;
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
				row.updatedAt());
	}

}
