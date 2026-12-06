package com.cxshield.backend.alert;

import static com.cxshield.backend.alert.AlertChannelRepository.AlertRuleRow;
import static com.cxshield.backend.alert.dto.AlertRuleDtos.CrisisRuleResponse;
import static com.cxshield.backend.alert.dto.AlertRuleDtos.SaveCrisisRuleRequest;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import org.springframework.stereotype.Service;

import com.cxshield.backend.account.AccountRepository;
import com.cxshield.backend.account.AccountRepository.BranchRow;
import com.cxshield.backend.common.ApiException;

@Service
public class AlertRuleService {

	private static final int DEFAULT_ONE_STAR_COUNT = 3;
	private static final int DEFAULT_WINDOW_MINUTES = 30;
	private static final BigDecimal DEFAULT_SATISFACTION_THRESHOLD = new BigDecimal("70");
	private static final String NO_PERMISSION = "Chỉ Chủ cơ sở hoặc Quản lý chi nhánh được cấu hình ngưỡng cảnh báo.";

	private final AccountRepository accountRepository;
	private final AlertChannelRepository alertChannelRepository;

	public AlertRuleService(AccountRepository accountRepository, AlertChannelRepository alertChannelRepository) {
		this.accountRepository = accountRepository;
		this.alertChannelRepository = alertChannelRepository;
	}

	public CrisisRuleResponse get(String token, UUID branchId) {
		requireBranch(token, branchId);
		return alertChannelRepository.findLowRatingRule(token, branchId)
			.map(rule -> toResponse(branchId, rule))
			.orElseGet(() -> defaults(branchId));
	}

	public CrisisRuleResponse save(String token, UUID branchId, SaveCrisisRuleRequest request) {
		BranchRow branch = requireBranch(token, branchId);
		AlertRuleRow existing = alertChannelRepository.findLowRatingRule(token, branchId).orElse(null);
		Map<String, Object> values = new LinkedHashMap<>();
		values.put("business_id", branch.businessId());
		values.put("branch_id", branchId);
		values.put("rule_name", "LOW_RATING");
		values.put("rule_type", "LOW_RATING");
		values.put("threshold_star", existing == null || existing.thresholdStar() == null ? 4 : existing.thresholdStar());
		values.put("threshold_count", request.oneStarCount());
		values.put("time_window_minutes", request.timeWindowMinutes());
		values.put("satisfaction_threshold", request.satisfactionThreshold());
		values.put("is_enabled", request.enabled());

		AlertRuleRow saved = existing == null
			? alertChannelRepository.insertAlertRule(token, values).orElseThrow(() -> ApiException.forbidden(NO_PERMISSION))
			: alertChannelRepository.updateAlertRule(token, existing.id(), values).orElseThrow(() -> ApiException.forbidden(NO_PERMISSION));
		return toResponse(branchId, saved);
	}

	private BranchRow requireBranch(String token, UUID branchId) {
		return accountRepository.findBranch(token, branchId)
			.orElseThrow(() -> ApiException.notFound("BRANCH_NOT_FOUND", "Không tìm thấy chi nhánh hoặc bạn không có quyền truy cập."));
	}

	private static CrisisRuleResponse defaults(UUID branchId) {
		return new CrisisRuleResponse(branchId, DEFAULT_ONE_STAR_COUNT, DEFAULT_WINDOW_MINUTES,
				DEFAULT_SATISFACTION_THRESHOLD, true);
	}

	private static CrisisRuleResponse toResponse(UUID branchId, AlertRuleRow rule) {
		return new CrisisRuleResponse(
				branchId,
				rule.thresholdCount() == null ? DEFAULT_ONE_STAR_COUNT : rule.thresholdCount(),
				rule.timeWindowMinutes() == null ? DEFAULT_WINDOW_MINUTES : rule.timeWindowMinutes(),
				rule.satisfactionThreshold() == null ? DEFAULT_SATISFACTION_THRESHOLD : rule.satisfactionThreshold(),
				rule.enabled());
	}
}
