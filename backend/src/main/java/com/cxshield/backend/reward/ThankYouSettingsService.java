package com.cxshield.backend.reward;

import java.util.Map;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import com.cxshield.backend.account.AccountRepository;
import com.cxshield.backend.account.AccountRepository.MembershipRow;
import com.cxshield.backend.audit.AuditLogService;
import com.cxshield.backend.common.ApiException;
import com.cxshield.backend.reward.ThankYouRewardRepository.BusinessDelayRow;
import com.cxshield.backend.reward.dto.RewardDtos.RewardSettingsResponse;

/**
 * Cấu hình thời gian gửi tin cảm ơn (thank_you_delay_minutes) của cơ sở.
 */
@Service
public class ThankYouSettingsService {

	private static final String OWNER = "OWNER";

	private final AccountRepository accountRepository;
	private final ThankYouRewardRepository rewardRepository;
	private final AuditLogService auditLogService;

	public ThankYouSettingsService(AccountRepository accountRepository, ThankYouRewardRepository rewardRepository) {
		this(accountRepository, rewardRepository, null);
	}

	@Autowired
	public ThankYouSettingsService(AccountRepository accountRepository, ThankYouRewardRepository rewardRepository,
			@Autowired(required = false) AuditLogService auditLogService) {
		this.accountRepository = accountRepository;
		this.rewardRepository = rewardRepository;
		this.auditLogService = auditLogService;
	}

	public RewardSettingsResponse getSettings(String token, UUID userId, UUID businessId) {
		requireMembership(token, userId, businessId);
		BusinessDelayRow business = rewardRepository.findBusiness(businessId)
			.orElseThrow(() -> ApiException.notFound("BUSINESS_NOT_FOUND", "Không tìm thấy cơ sở."));
		int delay = business.thankYouDelayMinutes() != null ? business.thankYouDelayMinutes() : 0;
		return new RewardSettingsResponse(businessId, delay);
	}

	public RewardSettingsResponse updateDelayMinutes(String token, UUID userId, UUID businessId, int delayMinutes) {
		// Audit: chặn giá trị âm lọt xuống DB (cột có CHECK >= 0 ở migration hardening).
		if (delayMinutes < 0) {
			throw ApiException.badRequest("INVALID_DELAY_MINUTES", "Thời gian gửi tin cảm ơn không được âm.");
		}
		MembershipRow membership = requireMembership(token, userId, businessId);
		if (!OWNER.equals(membership.roleName())) {
			throw ApiException.forbidden("Chỉ Chủ cơ sở được phép cấu hình thời gian gửi tin cảm ơn.");
		}
		Integer previousDelay = rewardRepository.findBusiness(businessId)
			.map(b -> b.thankYouDelayMinutes() != null ? b.thankYouDelayMinutes() : 0)
			.orElse(0);
		accountRepository.updateBusinessProfile(token, businessId, Map.of("thank_you_delay_minutes", delayMinutes));
		if (auditLogService != null) {
			auditLogService.record(businessId, userId, membership.roleName(), "UPDATE", "REWARD_SETTINGS",
					businessId.toString(), null,
					Map.of("thankYouDelayMinutes", previousDelay),
					Map.of("thankYouDelayMinutes", delayMinutes),
					"Cập nhật thời gian trễ gửi tin cảm ơn");
		}
		return new RewardSettingsResponse(businessId, delayMinutes);
	}

	private MembershipRow requireMembership(String token, UUID userId, UUID businessId) {
		return accountRepository.findActiveMemberships(token, userId)
			.stream()
			.filter(m -> businessId.equals(m.businessId()))
			.findFirst()
			.orElseThrow(() -> ApiException.notFound("BUSINESS_NOT_FOUND", "Không tìm thấy cơ sở."));
	}

}
