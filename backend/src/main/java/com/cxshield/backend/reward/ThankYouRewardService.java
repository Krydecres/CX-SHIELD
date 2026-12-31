package com.cxshield.backend.reward;

import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Autowired;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.beans.factory.annotation.Value;

import com.cxshield.backend.audit.AuditLogService;

import com.cxshield.backend.common.ApiException;
import com.cxshield.backend.db.Db;
import com.cxshield.backend.reward.ThankYouRewardRepository.BusinessDelayRow;
import com.cxshield.backend.reward.ThankYouRewardRepository.CustomerRow;
import com.cxshield.backend.reward.ThankYouRewardRepository.OutboundMessageRow;
import com.cxshield.backend.reward.ThankYouRewardRepository.RewardRow;
import com.cxshield.backend.reward.ThankYouRewardRepository.VoucherRow;
import com.cxshield.backend.reward.ThankYouSender.SendOutcome;
import com.cxshield.backend.reward.dto.RewardDtos.ClaimRewardRequest;
import com.cxshield.backend.reward.dto.RewardDtos.ClaimRewardResponse;

/**
 * Nghiệp vụ thu thập SĐT, cấp Voucher (chống cấp trùng) và gửi/lập lịch tin cảm ơn Zalo ZNS / SMS (E9.1).
 */
@Service
public class ThankYouRewardService {

	private static final Logger log = LoggerFactory.getLogger(ThankYouRewardService.class);

	private final ThankYouRewardRepository repository;
	private final ThankYouSender sender;
	private final Db db;
	@Autowired(required = false)
	private CustomerPortalTokenService portalTokens;
	@Value("${cxshield.frontend.url:http://localhost:3000}")
	private String frontendUrl = "http://localhost:3000";

	// SCRUM-167 audit: khóa theo phone+business để enforceFrequencyLimit (đếm → so sánh → tạo)
	// không bị race bởi 2 request song song cùng SĐT. Striped lock cố định, không phình bộ nhớ.
	private static final Object[] CLAIM_LOCK_STRIPES = new Object[128];

	static {
		java.util.Arrays.setAll(CLAIM_LOCK_STRIPES, i -> new Object());
	}

	@Autowired(required = false)
	private org.springframework.context.ApplicationEventPublisher eventPublisher;

	@Autowired(required = false)
	private AuditLogService auditLogService;

	@Autowired(required = false)
	private LoyaltyCardService loyaltyCardService;

	public ThankYouRewardService(ThankYouRewardRepository repository, ThankYouSender sender, Db db) {
		this.repository = repository;
		this.sender = sender;
		this.db = db;
	}

	public ClaimRewardResponse claimReward(ClaimRewardRequest request) {
		String phone = normalizePhone(request.phone());
		String channel = request.channel().trim().toUpperCase(Locale.ROOT);

		BusinessDelayRow business = repository.findBusiness(request.businessId())
			.orElseThrow(() -> ApiException.notFound("BUSINESS_NOT_FOUND", "Không tìm thấy cơ sở."));

		RewardRow reward = request.rewardId() == null
				? repository.findDefaultReward(request.businessId())
					.orElseThrow(() -> ApiException.badRequest("REWARD_NOT_CONFIGURED",
							"Cơ sở chưa cấu hình chương trình ưu đãi."))
				: repository.findRewardById(request.businessId(), request.rewardId())
					.orElseThrow(() -> ApiException.badRequest("REWARD_NOT_CONFIGURED",
							"Cơ sở chưa cấu hình chương trình ưu đãi."));

		CustomerRow customer = repository.findCustomerByPhone(request.businessId(), phone).orElse(null);
		if (customer == null) {
			customer = repository.createCustomer(request.businessId(), phone);
		}
		else {
			repository.touchCustomerVisit(customer.id());
		}

		final UUID targetRewardId = reward.id();
		final UUID customerId = customer.id();
		Object claimLock = CLAIM_LOCK_STRIPES[Math.floorMod(
				(request.businessId() + ":" + phone).hashCode(), CLAIM_LOCK_STRIPES.length)];
		VoucherRow voucher;
		synchronized (claimLock) {
			voucher = repository.findActiveVoucher(customerId, targetRewardId)
				.orElseGet(() -> {
					enforceFrequencyLimit(request.businessId(), phone, reward);
					return repository.createVoucher(customerId, targetRewardId, generateVoucherCode());
				});
		}

		String brandName = business.brandName() != null ? business.brandName() : "CX-SHIELD";
		String portalLink = buildPortalLink(customerId, request.businessId());
		String content = "Cảm ơn bạn đã ghé thăm " + brandName + "! Mã ưu đãi của bạn là: " + voucher.code()
				+ " Xem ví voucher và lịch sử khảo sát: " + portalLink;

		OutboundMessageRow existingMessage = repository.findLatestVoucherMessage(customerId, channel, voucher.code()).orElse(null);
		if (existingMessage == null && portalTokens == null) {
			existingMessage = repository.findExistingMessage(customerId, channel, content).orElse(null);
		}
		if (existingMessage != null && portalTokens == null) {
			return new ClaimRewardResponse(customerId, voucher.id(), voucher.code(), existingMessage.id(), channel,
					existingMessage.status(), false, existingMessage.scheduledAt(), existingMessage.sentAt(),
					existingMessage.content(), "Yêu cầu đã được ghi nhận trước đó.", null);
		}
		if (existingMessage != null && existingMessage.content() != null
				&& existingMessage.content().contains("/customer-portal?token=")
				&& !"FAILED".equals(existingMessage.status())) {
			int linkStart = existingMessage.content().lastIndexOf("http");
			portalLink = existingMessage.content().substring(linkStart).trim();
			content = existingMessage.content();
			return new ClaimRewardResponse(customerId, voucher.id(), voucher.code(), existingMessage.id(), channel,
					existingMessage.status(), false, existingMessage.scheduledAt(), existingMessage.sentAt(), content,
					"Yêu cầu đã được ghi nhận trước đó.", memberCardLink(customerId, request.businessId()), portalLink);
		}

		// SCRUM-620: API công khai luôn dùng cấu hình thank_you_delay_minutes của cơ sở (0..1440),
		// bỏ qua delayMinutes do client ẩn danh gửi lên.
		int delayMinutes = resolveDelayMinutes(business.thankYouDelayMinutes());
		OffsetDateTime now = OffsetDateTime.now();
		OffsetDateTime scheduledAt = now.plusMinutes(delayMinutes);

		if (delayMinutes > 0) {
			OutboundMessageRow scheduledMsg = repository.createOutboundMessage(customerId, channel, content,
					"PENDING", scheduledAt, null, null, null);
			return new ClaimRewardResponse(customerId, voucher.id(), voucher.code(), scheduledMsg.id(), channel,
					"PENDING", false, scheduledAt, null, content,
					"Tin nhắn cảm ơn sẽ được gửi sau " + delayMinutes + " phút.", memberCardLink(customerId, request.businessId()), portalLink);
		}

		SendOutcome outcome = sender.send(channel, phone, content, voucher.code());
		OffsetDateTime sentAt = "SENT".equals(outcome.status()) ? now : null;
		OutboundMessageRow msg = repository.createOutboundMessage(customerId, channel, content, outcome.status(),
				scheduledAt, sentAt, outcome.providerMsgId(), outcome.errorMessage());

		String notice = outcome.simulated()
				? "Đã cấp mã ưu đãi. Tin nhắn đang ở chế độ mô phỏng (chưa cấu hình nhà cung cấp " + channel + ")."
				: ("SENT".equals(outcome.status()) ? "Đã gửi tin nhắn cảm ơn kèm mã ưu đãi."
						: "Không gửi được tin nhắn: " + outcome.errorMessage());

		return new ClaimRewardResponse(customerId, voucher.id(), voucher.code(), msg.id(), channel, msg.status(),
				outcome.simulated(), scheduledAt, sentAt, content, notice, memberCardLink(customerId, request.businessId()), portalLink);
	}

	private String memberCardLink(UUID customerId, UUID businessId) {
		return loyaltyCardService == null ? null : loyaltyCardService.link(customerId, businessId);
	}

	private String buildPortalLink(UUID customerId, UUID businessId) {
		if (portalTokens == null) return "";
		String token = portalTokens.issue(customerId, businessId);
		String base = frontendUrl == null ? "http://localhost:3000" : frontendUrl.trim().replaceAll("/+$", "");
		return base + "/#/customer-portal?token=" + java.net.URLEncoder.encode(token, java.nio.charset.StandardCharsets.UTF_8);
	}

	public VoucherRow markVoucherUsed(UUID businessId, UUID branchId, String code) {
		return markVoucherUsed(null, null, businessId, branchId, code);
	}

	public VoucherRow markVoucherUsed(String token, UUID actorUserId, UUID businessId, UUID branchId, String code) {
		if (code == null || code.isBlank()) {
			throw ApiException.unprocessable("INVALID_VOUCHER_CODE", "Mã voucher không được để trống.");
		}
		// SCRUM-139 audit: voucher phải thuộc đúng cơ sở của thu ngân (qua rewards.business_id).
		VoucherRow existing = repository.findVoucherByCode(businessId, code.trim())
			.orElseThrow(() -> ApiException.notFound("VOUCHER_NOT_FOUND", "Không tìm thấy voucher."));
		if (!"ACTIVE".equalsIgnoreCase(existing.status())) {
			throw ApiException.conflict("VOUCHER_ALREADY_USED", "Voucher đã được sử dụng hoặc không còn hiệu lực.");
		}
		VoucherRow updated = repository.markVoucherUsed(existing.id());
		if (updated == null) {
			throw ApiException.conflict("VOUCHER_ALREADY_USED", "Voucher đã được sử dụng hoặc không còn hiệu lực.");
		}
		if (eventPublisher != null) {
			eventPublisher.publishEvent(new com.cxshield.backend.event.VoucherUsedEvent(
					updated.id(),
					updated.code(),
					businessId,
					branchId,
					updated.customerId(),
					java.time.Instant.now()));
		}
		if (auditLogService != null && actorUserId != null) {
			auditLogService.recordForUser(token, businessId, actorUserId, "APPROVE", "VOUCHER",
					updated.id().toString(), branchId,
					java.util.Map.of("code", existing.code(), "status", existing.status()),
					java.util.Map.of("code", updated.code(), "status", updated.status()),
					"Xác nhận sử dụng voucher tại quầy");
		}
		return updated;
	}

	static int resolveDelayMinutes(Integer businessDelay) {
		int value = businessDelay != null ? businessDelay : 0;
		return Math.max(0, Math.min(value, 1440));
	}

	/**
	 * SCRUM-167 (E19.2): chặn cấp voucher mới khi SĐT đã đạt giới hạn tần suất cấu hình
	 * (max_claims_per_phone trong claim_window_days ngày). Chỉ áp dụng khi cần cấp voucher
	 * mới — khách đã có voucher ACTIVE vẫn nhận lại đúng mã cũ (không tính là claim mới).
	 */
	private void enforceFrequencyLimit(UUID businessId, String phone, RewardRow reward) {
		int maxClaims = reward.maxClaimsPerPhone() != null && reward.maxClaimsPerPhone() >= 1
				? reward.maxClaimsPerPhone()
				: 1;
		int windowDays = reward.claimWindowDays() != null && reward.claimWindowDays() >= 1
				? reward.claimWindowDays()
				: 30;
		long prior = repository.countVouchersByPhoneInWindow(businessId, phone,
				OffsetDateTime.now().minusDays(windowDays));
		if (prior >= maxClaims) {
			// SCRUM-270 (E19.2): ghi log chặn tần suất voucher theo SĐT (best-effort, không làm sập logic chặn 429).
			try {
				Map<String, Object> logValues = new LinkedHashMap<>();
				logValues.put("business_id", businessId);
				logValues.put("masked_ip_or_phone", phone);
				logValues.put("reason", "REWARD_FREQUENCY_LIMIT: SĐT đã nhận tối đa " + maxClaims + " ưu đãi trong " + windowDays + " ngày");
				logValues.put("blocked_at", OffsetDateTime.now());
				db.insert(db.service(), "fraud_block_logs", logValues);
			}
			catch (RuntimeException ex) {
				log.warn("Không thể ghi fraud_block_logs khi chặn tần suất voucher: {}", ex.getMessage());
			}
			throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "REWARD_FREQUENCY_LIMIT_EXCEEDED",
					"Số điện thoại này đã nhận tối đa " + maxClaims + " ưu đãi trong " + windowDays
							+ " ngày gần nhất. Vui lòng quay lại sau khi hết thời gian chờ.");
		}
	}

	static String normalizePhone(String raw) {
		String trimmed = raw.trim().replaceAll("\\s+", "");
		if (trimmed.startsWith("+84")) {
			return "0" + trimmed.substring(3);
		}
		return trimmed;
	}

	private static String generateVoucherCode() {
		return "CX-" + UUID.randomUUID().toString().substring(0, 6).toUpperCase(Locale.ROOT);
	}

}
