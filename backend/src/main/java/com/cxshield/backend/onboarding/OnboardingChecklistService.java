package com.cxshield.backend.onboarding;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import com.cxshield.backend.account.AccountRepository;
import com.cxshield.backend.common.ApiException;
import com.cxshield.backend.onboarding.OnboardingChecklistRepository.ChecklistStepRow;

/** SCRUM-470 / E33.2 — checklist thiết lập ban đầu + hướng dẫn tương tác. */
@Service
public class OnboardingChecklistService {

	private static final Map<String, String> DEFAULT_TITLES = Map.of(
			"brand", "Cài đặt thương hiệu",
			"branch", "Thêm chi nhánh đầu tiên",
			"staff", "Thêm nhân sự và phân quyền",
			"qr", "Tạo mã QR khảo sát",
			"funnel", "Cấu hình phễu đánh giá",
			"review", "Kết nối Google Review");

	private static final Map<String, String> DEFAULT_SCREENS = Map.of(
			"brand", "D3-06", "branch", "D3-03", "staff", "D3-04", "qr", "D3-09", "funnel", "D3-07", "review", "D3-08");

	private final OnboardingChecklistRepository repository;
	private final AccountRepository accountRepository;
	private final Clock clock;

	@Autowired
	public OnboardingChecklistService(OnboardingChecklistRepository repository, AccountRepository accountRepository) {
		this(repository, accountRepository, Clock.systemUTC());
	}

	OnboardingChecklistService(OnboardingChecklistRepository repository, AccountRepository accountRepository, Clock clock) {
		this.repository = repository;
		this.accountRepository = accountRepository;
		this.clock = clock;
	}

	public ChecklistResponse getChecklist(String token, UUID userId, UUID businessId) {
		requireMember(token, userId, businessId);
		ensureDefaults(businessId);
		return summarize(repository.findByBusiness(businessId));
	}

	public ChecklistResponse markStep(String token, UUID userId, UUID businessId, UUID stepId, boolean skipped) {
		requireMember(token, userId, businessId);
		ChecklistStepRow row = repository.findById(stepId)
			.orElseThrow(() -> ApiException.notFound("STEP_NOT_FOUND", "Không tìm thấy bước thiết lập."));
		if (!businessId.equals(row.businessId())) {
			throw ApiException.notFound("STEP_NOT_FOUND", "Không tìm thấy bước thiết lập.");
		}
		OffsetDateTime now = OffsetDateTime.now(clock);
		repository.updateState(stepId, !skipped, skipped, now);
		return summarize(repository.findByBusiness(businessId));
	}

	public ChecklistResponse reset(String token, UUID userId, UUID businessId) {
		requireMember(token, userId, businessId);
		OffsetDateTime now = OffsetDateTime.now(clock);
		for (ChecklistStepRow row : repository.findByBusiness(businessId)) {
			repository.updateState(row.id(), false, false, now);
		}
		return summarize(repository.findByBusiness(businessId));
	}

	private void ensureDefaults(UUID businessId) {
		List<ChecklistStepRow> existing = repository.findByBusiness(businessId);
		if (!existing.isEmpty()) {
			return;
		}
		int position = 1;
		for (String code : repository.defaultStepCodes()) {
			OffsetDateTime now = OffsetDateTime.now(clock);
			repository.insert(new ChecklistStepRow(UUID.randomUUID(), businessId, code,
					DEFAULT_TITLES.getOrDefault(code, code), "Hướng dẫn thiết lập " + DEFAULT_TITLES.getOrDefault(code, code),
					DEFAULT_SCREENS.get(code), position++, code.equals("review"), false, null, null, now, now));
		}
	}

	private static ChecklistResponse summarize(List<ChecklistStepRow> rows) {
		int done = (int) rows.stream().filter(r -> r.completed() || r.skippedAt() != null).count();
		int percent = rows.isEmpty() ? 0 : (int) Math.round(done * 100.0 / rows.size());
		return new ChecklistResponse(rows, rows.size(), done, percent, percent == 100);
	}

	private void requireMember(String token, UUID userId, UUID businessId) {
		boolean member = accountRepository.findActiveMemberships(token, userId)
			.stream()
			.anyMatch(m -> businessId.equals(m.businessId()));
		if (!member) {
			throw ApiException.notFound("BUSINESS_NOT_FOUND", "Không tìm thấy cơ sở.");
		}
	}

	public record ChecklistResponse(List<ChecklistStepRow> steps, int total, int completed, int percent,
			boolean finished) {
	}

	public record MarkStepRequest(boolean skipped) {
	}
}
