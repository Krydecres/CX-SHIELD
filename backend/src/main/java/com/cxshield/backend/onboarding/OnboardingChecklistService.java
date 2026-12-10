package com.cxshield.backend.onboarding;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import com.cxshield.backend.account.AccountRepository;
import com.cxshield.backend.common.ApiException;
import com.cxshield.backend.onboarding.OnboardingChecklistRepository.ChecklistStepRow;

/** SCRUM-470 / E33.2 — checklist thiết lập ban đầu + hướng dẫn tương tác. */
@Service
public class OnboardingChecklistService {

	private static final Map<String, String> DEFAULT_TITLES = Map.of(
			"place", "Liên kết Google Place ID",
			"qr", "Tạo mã QR khảo sát",
			"alert", "Cấu hình kênh cảnh báo",
			"print", "In ấn phẩm tại bàn",
			"brand", "Cài đặt thương hiệu",
			"branch", "Thêm chi nhánh đầu tiên",
			"staff", "Thêm nhân sự và phân quyền",
			"funnel", "Cấu hình phễu đánh giá",
			"review", "Kết nối Google Review");

	private static final Map<String, String> DEFAULT_SCREENS = Map.of(
			"place", "D3-05", "qr", "D3-09", "alert", "D4-01", "print", "D3-11", "brand", "D3-06", "branch", "D3-03",
			"staff", "D3-04", "funnel", "D3-07", "review", "D3-08");

	/** Màn hình đích trong ứng dụng để mở đúng chỗ cần thao tác. */
	private static final Map<String, String> DEFAULT_PATHS = Map.of(
			"place", "/funnel/google-place", "qr", "/qr-management", "alert", "/alerts/channels",
			"print", "/print-materials", "brand", "/brand-settings", "branch", "/branches", "staff", "/staff",
			"funnel", "/funnel/keywords", "review", "/funnel/review-platforms");

	/** Nhãn nút cần bấm — hướng dẫn tương tác đúng chỗ thay vì chỉ mô tả chung. */
	private static final Map<String, String> DEFAULT_LABELS = Map.of(
			"place", "Lưu Place ID", "qr", "Tạo mã QR", "alert", "Thêm kênh", "print", "In ấn phẩm",
			"brand", "Lưu thương hiệu", "branch", "Thêm chi nhánh", "staff", "Thêm nhân sự", "funnel", "Lưu từ khoá",
			"review", "Kết nối");

	/** SCRUM-594: vai trò được phép thay đổi checklist thiết lập của cơ sở. */
	private static final Set<String> MANAGER_ROLES = Set.of("OWNER", "BRANCH_MANAGER");

	private static final Map<String, String> DEFAULT_DESCRIPTIONS = Map.of(
			"place", "Mở D3-05, dán Place ID của cơ sở rồi bấm \"Lưu Place ID\".",
			"qr", "Mở D3-09, thêm bàn rồi bấm \"Tạo mã QR\" và in dán tại bàn.",
			"alert", "Mở D4-01, bấm \"Thêm kênh\" để nhận cảnh báo khi có đánh giá xấu.",
			"print", "Mở phần in ấn phẩm, bấm \"In ấn phẩm\" để làm tài liệu hướng dẫn khách.",
			"brand", "Mở D3-06, cập nhật tên thương hiệu rồi bấm \"Lưu thương hiệu\".",
			"branch", "Mở D3-03, bấm \"Thêm chi nhánh\" và điền thông tin chi nhánh đầu tiên.",
			"staff", "Mở D3-04, bấm \"Thêm nhân sự\" rồi gán quyền phù hợp.",
			"funnel", "Mở D3-07, thêm từ khoá rồi bấm \"Lưu từ khoá\".",
			"review", "Mở D3-08, bấm \"Kết nối\" để liên kết Google Review.");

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
		requireManager(token, userId, businessId);
		ChecklistStepRow row = repository.findById(stepId)
			.orElseThrow(() -> ApiException.notFound("STEP_NOT_FOUND", "Không tìm thấy bước thiết lập."));
		if (!businessId.equals(row.businessId())) {
			throw ApiException.notFound("STEP_NOT_FOUND", "Không tìm thấy bước thiết lập.");
		}
		// SCRUM-593: bước bắt buộc (Place ID, kênh cảnh báo) là điều kiện để cơ sở vận hành
		// được. Cho bỏ qua sẽ đẩy tiến độ lên 100% dù thiết lập còn thiếu.
		if (skipped && row.required()) {
			throw ApiException.badRequest("REQUIRED_STEP_CANNOT_SKIP",
					"Bước \"" + row.title() + "\" là bắt buộc, không thể bỏ qua. Vui lòng hoàn thành bước này.");
		}
		OffsetDateTime now = OffsetDateTime.now(clock);
		repository.updateState(stepId, !skipped, skipped, now);
		return summarize(repository.findByBusiness(businessId));
	}

	public ChecklistResponse reset(String token, UUID userId, UUID businessId) {
		requireManager(token, userId, businessId);
		OffsetDateTime now = OffsetDateTime.now(clock);
		for (ChecklistStepRow row : repository.findByBusiness(businessId)) {
			repository.updateState(row.id(), false, false, now);
		}
		return summarize(repository.findByBusiness(businessId));
	}

	private void ensureDefaults(UUID businessId) {
		List<ChecklistStepRow> existing = repository.findByBusiness(businessId);
		Set<String> existingCodes = existing.stream()
			.map(ChecklistStepRow::stepCode)
			.collect(Collectors.toSet());
		int position = existing.stream()
			.mapToInt(ChecklistStepRow::position)
			.max()
			.orElse(0) + 1;
		for (String code : repository.defaultStepCodes()) {
			if (existingCodes.contains(code)) {
				continue;
			}
			OffsetDateTime now = OffsetDateTime.now(clock);
			repository.insert(new ChecklistStepRow(UUID.randomUUID(), businessId, code,
					DEFAULT_TITLES.getOrDefault(code, code),
					DEFAULT_DESCRIPTIONS.getOrDefault(code, "Hướng dẫn thiết lập " + DEFAULT_TITLES.getOrDefault(code, code)),
					DEFAULT_SCREENS.get(code), DEFAULT_PATHS.get(code), DEFAULT_LABELS.get(code), position++,
					code.equals("place") || code.equals("alert"), false, null, null, now, now));
		}
		// Bổ sung hướng dẫn cho các bước đã tạo trước khi có 2 cột target_*.
		OffsetDateTime now = OffsetDateTime.now(clock);
		for (ChecklistStepRow row : existing) {
			if (row.targetPath() == null || row.targetPath().isBlank()) {
				repository.updateGuidance(row.id(), DEFAULT_PATHS.get(row.stepCode()),
						DEFAULT_LABELS.get(row.stepCode()), now);
			}
		}
	}

	private static ChecklistResponse summarize(List<ChecklistStepRow> rows) {
		// SCRUM-593: dữ liệu cũ có thể đã lưu skipped cho bước bắt buộc trước khi có guard,
		// nên khi tính tiến độ vẫn phải loại các bước đó ra.
		int done = (int) rows.stream()
			.filter(r -> r.completed() || (r.skippedAt() != null && !r.required()))
			.count();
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

	/**
	 * SCRUM-594: checklist thiết lập là cấu hình của cơ sở. Chỉ OWNER và BRANCH_MANAGER được
	 * đánh dấu/đặt lại; STAFF và CASHIER chỉ được xem tiến độ.
	 */
	private void requireManager(String token, UUID userId, UUID businessId) {
		boolean manager = accountRepository.findActiveMemberships(token, userId)
			.stream()
			.anyMatch(m -> businessId.equals(m.businessId())
					&& MANAGER_ROLES.contains(m.roleName() == null ? "" : m.roleName().toUpperCase(Locale.ROOT)));
		if (!manager) {
			throw new ApiException(org.springframework.http.HttpStatus.FORBIDDEN, "FORBIDDEN",
					"Chỉ chủ cơ sở hoặc quản lý chi nhánh mới được thay đổi checklist thiết lập.");
		}
	}

	public record ChecklistResponse(List<ChecklistStepRow> steps, int total, int completed, int percent,
			boolean finished) {
	}

	public record MarkStepRequest(boolean skipped) {
	}
}
