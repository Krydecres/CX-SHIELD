package com.cxshield.backend.review.autoreply;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import com.cxshield.backend.account.AccountRepository;
import com.cxshield.backend.audit.AuditLogService;
import com.cxshield.backend.common.ApiException;
import com.cxshield.backend.review.autoreply.AutoReplyDtos.AutoReplyExecutionItem;
import com.cxshield.backend.review.autoreply.AutoReplyDtos.AutoReplyRuleResponse;
import com.cxshield.backend.review.autoreply.AutoReplyDtos.AutoReplyRunResult;
import com.cxshield.backend.review.autoreply.AutoReplyDtos.AutoReplyTemplateOption;
import com.cxshield.backend.review.autoreply.AutoReplyDtos.SaveAutoReplyRuleRequest;
import com.cxshield.backend.review.autoreply.AutoReplyRepository.PendingReviewRow;
import com.cxshield.backend.review.autoreply.AutoReplyRepository.RuleRow;
import com.cxshield.backend.review.autoreply.AutoReplyRepository.TemplateRow;

/**
 * SCRUM-292 (E12.3 / D4-08): Quy tắc tự động gửi lời cảm ơn ngẫu nhiên từ danh sách kịch bản mẫu
 * cho các đánh giá 5 sao không có lời nhắn (Rating-only) sau độ trễ tự nhiên (mặc định 15–30 phút).
 */
@Service
public class AutoReplyService {

	private static final Logger log = LoggerFactory.getLogger(AutoReplyService.class);

	private static final List<String> MANAGER_ROLES = List.of("OWNER", "BRANCH_MANAGER");
	private static final int MIN_ALLOWED_DELAY = 5;
	private static final int MAX_ALLOWED_DELAY = 120;
	private static final int DEFAULT_MIN_DELAY = 15;
	private static final int DEFAULT_MAX_DELAY = 30;

	private final AccountRepository accountRepository;
	private final AutoReplyRepository repository;
	private final Clock clock;
	private final Random random;

	@Autowired(required = false)
	private AuditLogService auditLogService;

	@Autowired
	public AutoReplyService(AccountRepository accountRepository, AutoReplyRepository repository) {
		this(accountRepository, repository, Clock.systemUTC(), new Random());
	}

	AutoReplyService(AccountRepository accountRepository, AutoReplyRepository repository, Clock clock, Random random) {
		this.accountRepository = accountRepository;
		this.repository = repository;
		this.clock = clock;
		this.random = random;
	}

	public AutoReplyRuleResponse getRule(String token, UUID userId, UUID businessId, UUID branchId) {
		requireMember(token, userId, businessId);
		verifyBranchBelongs(token, businessId, branchId);
		return repository.findRule(businessId, branchId)
			.map(AutoReplyService::toDto)
			.orElseGet(() -> new AutoReplyRuleResponse(null, businessId, branchId, false, 5, true,
					DEFAULT_MIN_DELAY, DEFAULT_MAX_DELAY, List.of(), null));
	}

	public AutoReplyRuleResponse saveRule(String token, UUID userId, UUID businessId, UUID branchId,
			SaveAutoReplyRuleRequest request) {
		requireManager(token, userId, businessId);
		verifyBranchBelongs(token, businessId, branchId);
		if (request == null) {
			throw ApiException.badRequest("REQUEST_REQUIRED", "Thiếu thông tin cấu hình quy tắc tự động phản hồi.");
		}

		boolean enabled = Boolean.TRUE.equals(request.enabled());
		int minDelay = request.minDelayMinutes() == null ? DEFAULT_MIN_DELAY : request.minDelayMinutes();
		int maxDelay = request.maxDelayMinutes() == null ? DEFAULT_MAX_DELAY : request.maxDelayMinutes();
		if (minDelay < MIN_ALLOWED_DELAY || maxDelay > MAX_ALLOWED_DELAY || minDelay > maxDelay) {
			throw ApiException.unprocessable("INVALID_DELAY_RANGE",
					"Độ trễ tự nhiên phải nằm trong khoảng 5–120 phút và tối thiểu không lớn hơn tối đa.");
		}

		List<UUID> requestedIds = request.templateIds() == null ? List.of()
				: request.templateIds().stream().filter(java.util.Objects::nonNull).distinct().toList();
		if (enabled && requestedIds.isEmpty()) {
			throw ApiException.unprocessable("TEMPLATES_REQUIRED",
					"Vui lòng chọn ít nhất 1 kịch bản mẫu cảm ơn trước khi bật tự động phản hồi.");
		}

		if (!requestedIds.isEmpty()) {
			Map<UUID, TemplateRow> available = new LinkedHashMap<>();
			for (TemplateRow t : repository.findActiveTemplates(businessId)) {
				available.put(t.id(), t);
			}
			for (UUID tid : requestedIds) {
				if (!available.containsKey(tid)) {
					throw ApiException.unprocessable("INVALID_TEMPLATE",
							"Một hoặc nhiều mẫu phản hồi không tồn tại hoặc không thuộc cơ sở này.");
				}
			}
		}

		Instant now = Instant.now(clock);
		RuleRow toSave = new RuleRow(
				repository.findRule(businessId, branchId).map(RuleRow::id).orElseGet(UUID::randomUUID),
				businessId,
				branchId,
				enabled,
				5,
				true,
				minDelay,
				maxDelay,
				requestedIds,
				now);
		RuleRow saved = repository.saveRule(toSave, userId);

		if (auditLogService != null) {
			auditLogService.recordForUser(token, businessId, userId, "UPDATE", "AUTO_REPLY_RULE",
					saved.id().toString(), branchId,
					Map.of("action", "save_auto_reply_rule"),
					Map.of("enabled", saved.isEnabled(), "minDelay", saved.minDelayMinutes(),
							"maxDelay", saved.maxDelayMinutes(), "templateCount", requestedIds.size()),
					"Cập nhật quy tắc tự động phản hồi đánh giá 5 sao không lời nhắn");
		}
		return toDto(saved);
	}

	public List<AutoReplyTemplateOption> listTemplates(String token, UUID userId, UUID businessId) {
		requireMember(token, userId, businessId);
		return repository.findActiveTemplates(businessId).stream()
			.map(t -> new AutoReplyTemplateOption(t.id(), t.content(), t.usage()))
			.toList();
	}

	/**
	 * Chạy (hoặc chạy thử dryRun) kiểm tra đánh giá 5 sao không lời nhắn chưa phản hồi theo quy tắc đã lưu.
	 */
	public AutoReplyRunResult processPending(String token, UUID userId, UUID businessId, UUID branchId,
			boolean dryRun) {
		requireManager(token, userId, businessId);
		verifyBranchBelongs(token, businessId, branchId);

		RuleRow rule = repository.findRule(businessId, branchId)
			.orElseThrow(() -> ApiException.unprocessable("RULE_NOT_CONFIGURED",
					"Chưa thiết lập quy tắc tự động phản hồi 5 sao."));
		if (!rule.isEnabled() && !dryRun) {
			throw ApiException.unprocessable("RULE_DISABLED",
					"Quy tắc tự động phản hồi đang tắt. Vui lòng bật trước khi thực thi.");
		}

		return process(rule, businessId, branchId, userId, dryRun);
	}

	/** Chạy mọi quy tắc đang bật (gọi từ {@link AutoReplyJob}). Trả về số đánh giá đã trả lời. */
	public int runEnabledRules() {
		int replied = 0;
		for (RuleRow rule : repository.findEnabledRules()) {
			try {
				replied += process(rule, rule.businessId(), rule.branchId(), null, false).replied();
			}
			catch (RuntimeException ex) {
				// Một quy tắc lỗi (ví dụ mẫu đã bị xoá) không được chặn cơ sở khác.
				log.warn("Không chạy được quy tắc trả lời 5 sao {}: {}", rule.id(), ex.getMessage());
			}
		}
		return replied;
	}

	private AutoReplyRunResult process(RuleRow rule, UUID businessId, UUID branchId, UUID userId, boolean dryRun) {
		Map<UUID, TemplateRow> templatesById = new LinkedHashMap<>();
		for (TemplateRow t : repository.findActiveTemplates(businessId)) {
			templatesById.put(t.id(), t);
		}
		List<TemplateRow> pool = (rule.templateIds() == null ? List.<UUID>of() : rule.templateIds()).stream()
			.map(templatesById::get)
			.filter(java.util.Objects::nonNull)
			.toList();
		if (pool.isEmpty()) {
			throw ApiException.unprocessable("TEMPLATES_REQUIRED",
					"Không có mẫu phản hồi hợp lệ nào trong quy tắc.");
		}

		List<PendingReviewRow> pending = repository.findPendingReviews(businessId, branchId);
		Instant now = Instant.now(clock);
		int eligible = 0;
		int scheduled = 0;
		int replied = 0;
		List<AutoReplyExecutionItem> items = new ArrayList<>();

		for (PendingReviewRow review : pending) {
			if (!isFiveStarRatingOnly(review)) {
				continue;
			}
			eligible++;
			TemplateRow chosen = pool.get(random.nextInt(pool.size()));
			int delayMinutes = pickNaturalDelay(rule.minDelayMinutes(), rule.maxDelayMinutes());
			Instant baseTime = review.reviewTime() != null ? review.reviewTime() : now;
			Instant scheduledFor = baseTime.plus(delayMinutes, ChronoUnit.MINUTES);
			boolean dueNow = !now.isBefore(scheduledFor);

			String status;
			if (dueNow && !dryRun) {
				repository.recordReply(review.id(), chosen.id(), chosen.content(), userId, now);
				replied++;
				status = "REPLIED";
			}
			else if (dueNow) {
				replied++;
				status = "READY_TO_SEND";
			}
			else {
				scheduled++;
				status = "SCHEDULED";
			}

			items.add(new AutoReplyExecutionItem(
					review.id(),
					review.reviewerName(),
					chosen.id(),
					chosen.content(),
					delayMinutes,
					scheduledFor,
					status));
		}

		return new AutoReplyRunResult(pending.size(), eligible, scheduled, replied, items);
	}

	static boolean isFiveStarRatingOnly(PendingReviewRow review) {
		return review != null
				&& review.rating() == 5
				&& (review.content() == null || review.content().isBlank());
	}

	private int pickNaturalDelay(int minDelay, int maxDelay) {
		if (maxDelay <= minDelay) {
			return minDelay;
		}
		return minDelay + random.nextInt(maxDelay - minDelay + 1);
	}

	private void requireMember(String token, UUID userId, UUID businessId) {
		boolean ok = accountRepository.findActiveMemberships(token, userId).stream()
			.anyMatch(m -> businessId.equals(m.businessId()) && "ACTIVE".equalsIgnoreCase(m.status()));
		if (!ok) {
			throw new ApiException(HttpStatus.FORBIDDEN, "BUSINESS_FORBIDDEN",
					"Bạn không có quyền truy cập cấu hình của cơ sở này.");
		}
	}

	private void requireManager(String token, UUID userId, UUID businessId) {
		boolean ok = accountRepository.findActiveMemberships(token, userId).stream()
			.filter(m -> businessId.equals(m.businessId()) && "ACTIVE".equalsIgnoreCase(m.status()))
			.anyMatch(m -> MANAGER_ROLES.contains(m.roleName()));
		if (!ok) {
			throw new ApiException(HttpStatus.FORBIDDEN, "AUTO_REPLY_FORBIDDEN",
					"Chỉ Chủ cơ sở hoặc Quản lý chi nhánh được thiết lập quy tắc tự động phản hồi.");
		}
	}

	private void verifyBranchBelongs(String token, UUID businessId, UUID branchId) {
		if (branchId == null) {
			return;
		}
		var branch = accountRepository.findBranch(token, branchId)
			.orElseThrow(() -> ApiException.notFound("BRANCH_NOT_FOUND", "Không tìm thấy chi nhánh."));
		if (!businessId.equals(branch.businessId())) {
			throw new ApiException(HttpStatus.FORBIDDEN, "BRANCH_FORBIDDEN", "Chi nhánh không thuộc cơ sở này.");
		}
	}

	private static AutoReplyRuleResponse toDto(RuleRow row) {
		return new AutoReplyRuleResponse(row.id(), row.businessId(), row.branchId(), row.isEnabled(),
				row.targetRating(), row.ratingOnly(), row.minDelayMinutes(), row.maxDelayMinutes(),
				row.templateIds() == null ? List.of() : row.templateIds(), row.updatedAt());
	}
}
