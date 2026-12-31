package com.cxshield.backend.abtest;

import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import com.cxshield.backend.abtest.AbTestDtos.AbTestDto;
import com.cxshield.backend.abtest.AbTestDtos.AbTestListResponse;
import com.cxshield.backend.abtest.AbTestDtos.AbTestVariantDto;
import com.cxshield.backend.abtest.AbTestDtos.AssignVariantResponse;
import com.cxshield.backend.abtest.AbTestDtos.UpsertAbTestRequest;
import com.cxshield.backend.abtest.AbTestDtos.VariantInputRequest;
import com.cxshield.backend.abtest.AbTestRepository.TestRow;
import com.cxshield.backend.abtest.AbTestRepository.VariantRow;
import com.cxshield.backend.account.AccountRepository;
import com.cxshield.backend.account.AccountRepository.BranchRow;
import com.cxshield.backend.account.AccountRepository.MembershipRow;
import com.cxshield.backend.common.ApiException;

/**
 * SCRUM-490 (E34.3 / D6-09): Nghiệp vụ chạy song song 2 phiên bản A/B nội dung phễu,
 * đo tỷ lệ hoàn thành khảo sát & tỷ lệ bấm sang Google, và chốt phiên bản thắng cuộc.
 */
@Service
public class AbTestService {

	private static final Set<String> VALID_POSITIONS = Set.of(
			AbTestDtos.POS_TOP,
			AbTestDtos.POS_BOTTOM,
			AbTestDtos.POS_STICKY_BOTTOM);
	private static final Set<String> VALID_EDIT_STATUSES = Set.of(
			AbTestDtos.STATUS_RUNNING,
			AbTestDtos.STATUS_PAUSED);
	private static final Set<String> MANAGER_ROLES = Set.of("OWNER", "BRANCH_MANAGER");

	private final AccountRepository accountRepository;
	private final AbTestRepository repository;

	public AbTestService(AccountRepository accountRepository, AbTestRepository repository) {
		this.accountRepository = accountRepository;
		this.repository = repository;
	}

	public AbTestListResponse listTests(String token, UUID userId, UUID businessId) {
		MembershipRow membership = requireMembership(token, userId, businessId);
		List<TestRow> rows = repository.findTestsByBusiness(businessId);
		if (!isBusinessWideRole(membership.roleName())) {
			Set<UUID> allowed = allowedBranchIds(token, businessId);
			rows = rows.stream()
					.filter(t -> t.branchId() == null || allowed.contains(t.branchId()))
					.toList();
		}
		List<AbTestDto> items = rows.stream()
				.map(t -> toDto(t, repository.findVariantsByTest(t.id())))
				.toList();
		int runningCount = (int) items.stream()
				.filter(i -> AbTestDtos.STATUS_RUNNING.equals(i.status()))
				.count();
		return new AbTestListResponse(items, runningCount, canManage(membership));
	}

	public AbTestDto createTest(String token, UUID userId, UUID businessId, UpsertAbTestRequest request) {
		MembershipRow membership = requireManager(token, userId, businessId);
		ValidatedExperiment v = validateExperiment(request);
		UUID effectiveBranchId = resolveBranchForMutation(token, membership, businessId, v.branchId());
		TestRow saved = repository.saveTestWithVariants(
				new TestRow(null, businessId, effectiveBranchId, v.name(), v.status(), null, userId, null, null, null),
				v.varA(),
				v.varB(),
				true);
		return toDto(saved, repository.findVariantsByTest(saved.id()));
	}

	public AbTestDto updateTest(String token, UUID userId, UUID businessId, UUID testId,
			UpsertAbTestRequest request) {
		MembershipRow membership = requireManager(token, userId, businessId);
		TestRow existing = repository.findTestById(testId)
				.filter(t -> businessId.equals(t.businessId()))
				.orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "AB_TEST_NOT_FOUND",
						"Không tìm thấy thử nghiệm A/B."));
		verifyTestBranchAccess(token, membership, businessId, existing.branchId());
		if (AbTestDtos.STATUS_CONCLUDED.equals(existing.status())) {
			throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, "AB_TEST_CONCLUDED",
					"Thử nghiệm A/B đã kết thúc và chốt phiên bản thắng, không thể chỉnh sửa.");
		}
		ValidatedExperiment v = validateExperiment(request);
		UUID effectiveBranchId = resolveBranchForMutation(token, membership, businessId, v.branchId());
		TestRow saved = repository.saveTestWithVariants(
				new TestRow(existing.id(), businessId, effectiveBranchId, v.name(), v.status(),
						existing.winnerVariantKey(), existing.createdBy(), existing.createdAt(), Instant.now(), null),
				v.varA(),
				v.varB(),
				false);
		return toDto(saved, repository.findVariantsByTest(saved.id()));
	}

	public AbTestDto selectWinner(String token, UUID userId, UUID businessId, UUID testId, String variantKey) {
		MembershipRow membership = requireManager(token, userId, businessId);
		String normKey = variantKey == null ? "" : variantKey.trim().toUpperCase(Locale.ROOT);
		if (!"A".equals(normKey) && !"B".equals(normKey)) {
			throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, "INVALID_VARIANT_KEY",
					"Phiên bản được chọn phải là A hoặc B.");
		}
		TestRow existing = repository.findTestById(testId)
				.filter(t -> businessId.equals(t.businessId()))
				.orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "AB_TEST_NOT_FOUND",
						"Không tìm thấy thử nghiệm A/B."));
		verifyTestBranchAccess(token, membership, businessId, existing.branchId());
		TestRow updated = repository.markWinner(businessId, testId, normKey)
				.orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "AB_TEST_NOT_FOUND",
						"Không tìm thấy thử nghiệm A/B."));
		return toDto(updated, repository.findVariantsByTest(testId));
	}

	public void deleteTest(String token, UUID userId, UUID businessId, UUID testId) {
		MembershipRow membership = requireManager(token, userId, businessId);
		TestRow existing = repository.findTestById(testId)
				.filter(t -> businessId.equals(t.businessId()))
				.orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "AB_TEST_NOT_FOUND",
						"Không tìm thấy thử nghiệm A/B để xóa."));
		verifyTestBranchAccess(token, membership, businessId, existing.branchId());
		if (!repository.deleteTest(businessId, testId)) {
			throw new ApiException(HttpStatus.NOT_FOUND, "AB_TEST_NOT_FOUND",
					"Không tìm thấy thử nghiệm A/B để xóa.");
		}
	}

	public Optional<AssignVariantResponse> assignPublicVariant(UUID businessId, String visitorKey) {
		return assignPublicVariant(businessId, null, visitorKey);
	}

	/** {@code branchId}: chi nhánh khách đang quét; thử nghiệm riêng của chi nhánh khác không áp dụng. */
	public Optional<AssignVariantResponse> assignPublicVariant(UUID businessId, UUID branchId, String visitorKey) {
		if (businessId == null) {
			return Optional.empty();
		}
		Optional<TestRow> active = repository.findTestsByBusiness(businessId).stream()
				.filter(t -> AbTestDtos.STATUS_RUNNING.equals(t.status()))
				.filter(t -> branchId == null || t.branchId() == null || branchId.equals(t.branchId()))
				.findFirst();
		if (active.isEmpty()) {
			return Optional.empty();
		}
		TestRow test = active.get();
		List<VariantRow> variants = repository.findVariantsByTest(test.id());
		if (variants.size() < 2) {
			return Optional.empty();
		}
		VariantRow varA = variants.stream().filter(v -> "A".equals(v.variantKey())).findFirst().orElse(variants.get(0));
		VariantRow varB = variants.stream().filter(v -> "B".equals(v.variantKey())).findFirst().orElse(variants.get(1));

		String seed = (visitorKey == null || visitorKey.isBlank()) ? UUID.randomUUID().toString() : visitorKey.trim();
		int bucket = Math.floorMod(seed.hashCode(), 100);
		VariantRow chosen = bucket < varA.trafficWeight() ? varA : varB;
		VariantRow incremented = repository.incrementMetric(chosen.id(), "impressions").orElse(chosen);
		return Optional.of(new AssignVariantResponse(test.id(), toVariantDto(incremented)));
	}

	public AbTestVariantDto recordPublicEvent(UUID variantId, String eventType) {
		String normEvent = eventType == null ? "" : eventType.trim().toUpperCase(Locale.ROOT);
		String col = switch (normEvent) {
			case AbTestDtos.EVENT_SURVEY_COMPLETED -> "survey_completions";
			case AbTestDtos.EVENT_GOOGLE_CLICKED -> "google_clicks";
			default -> throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, "INVALID_EVENT_TYPE",
					"Loại sự kiện chỉ hỗ trợ SURVEY_COMPLETED hoặc GOOGLE_CLICKED.");
		};
		VariantRow updated = repository.incrementMetric(variantId, col)
				.orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "VARIANT_NOT_FOUND",
						"Không tìm thấy phiên bản thử nghiệm A/B."));
		return toVariantDto(updated);
	}

	private ValidatedExperiment validateExperiment(UpsertAbTestRequest request) {
		if (request == null || request.variantA() == null || request.variantB() == null) {
			throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, "VALIDATION_ERROR",
					"Thử nghiệm A/B phải có đầy đủ cấu hình cho cả Phiên bản A và Phiên bản B.");
		}
		String name = request.name() == null ? "" : request.name().trim();
		if (name.isEmpty() || name.length() > 160) {
			throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, "INVALID_NAME",
					"Tên thử nghiệm A/B bắt buộc nhập và tối đa 160 ký tự.");
		}
		String status = request.status() == null || request.status().isBlank()
				? AbTestDtos.STATUS_RUNNING
				: request.status().trim().toUpperCase(Locale.ROOT);
		if (!VALID_EDIT_STATUSES.contains(status)) {
			throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, "INVALID_STATUS",
					"Trạng thái thử nghiệm chỉ chấp nhận RUNNING hoặc PAUSED.");
		}

		VariantRow varA = validateSingleVariant("A", request.variantA());
		VariantRow varB = validateSingleVariant("B", request.variantB());
		if (varA.trafficWeight() + varB.trafficWeight() != 100) {
			throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, "INVALID_TRAFFIC_SPLIT",
					"Tổng tỷ lệ phân bổ lưu lượng của Bản A và Bản B phải bằng đúng 100%.");
		}
		return new ValidatedExperiment(request.branchId(), name, status, varA, varB);
	}

	private static VariantRow validateSingleVariant(String key, VariantInputRequest in) {
		int weight = in.trafficWeight() != null ? in.trafficWeight() : 50;
		if (weight < 10 || weight > 90) {
			throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, "INVALID_TRAFFIC_WEIGHT",
					"Tỷ lệ lưu lượng Bản " + key + " phải từ 10% đến 90%.");
		}
		String headline = in.headlineText() == null ? "" : in.headlineText().trim();
		if (headline.length() < 5 || headline.length() > 300) {
			throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, "INVALID_HEADLINE",
					"Lời mời đánh giá của Bản " + key + " phải từ 5 đến 300 ký tự.");
		}
		String cta = in.ctaText() == null ? "" : in.ctaText().trim();
		if (cta.length() < 2 || cta.length() > 80) {
			throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, "INVALID_CTA",
					"Nhãn nút bấm (CTA) của Bản " + key + " phải từ 2 đến 80 ký tự.");
		}
		String pos = in.buttonPosition() == null || in.buttonPosition().isBlank()
				? AbTestDtos.POS_BOTTOM
				: in.buttonPosition().trim().toUpperCase(Locale.ROOT);
		if (!VALID_POSITIONS.contains(pos)) {
			throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, "INVALID_BUTTON_POSITION",
					"Vị trí nút của Bản " + key + " chỉ hỗ trợ TOP, BOTTOM hoặc STICKY_BOTTOM.");
		}
		String img = in.bannerImageUrl() == null || in.bannerImageUrl().isBlank()
				? null
				: in.bannerImageUrl().trim();
		return new VariantRow(null, null, key, weight, headline, cta, img, pos, 0, 0, 0);
	}

	private AbTestDto toDto(TestRow t, List<VariantRow> variants) {
		AbTestVariantDto dtoA = variants.stream()
				.filter(v -> "A".equals(v.variantKey()))
				.findFirst()
				.map(AbTestService::toVariantDto)
				.orElse(null);
		AbTestVariantDto dtoB = variants.stream()
				.filter(v -> "B".equals(v.variantKey()))
				.findFirst()
				.map(AbTestService::toVariantDto)
				.orElse(null);

		String recommended = computeRecommendedWinner(dtoA, dtoB);
		return new AbTestDto(
				t.id(),
				t.businessId(),
				t.branchId(),
				t.name(),
				t.status(),
				t.winnerVariantKey(),
				recommended,
				dtoA,
				dtoB,
				t.createdAt(),
				t.updatedAt(),
				t.concludedAt());
	}

	private static String computeRecommendedWinner(AbTestVariantDto a, AbTestVariantDto b) {
		if (a == null || b == null || a.impressions() < 10 || b.impressions() < 10) {
			return null;
		}
		double scoreA = a.googleCtrPct() * 0.6 + a.completionRatePct() * 0.4;
		double scoreB = b.googleCtrPct() * 0.6 + b.completionRatePct() * 0.4;
		if (Math.abs(scoreA - scoreB) < 0.5) {
			return null;
		}
		return scoreA > scoreB ? "A" : "B";
	}

	private static AbTestVariantDto toVariantDto(VariantRow v) {
		double completionPct = v.impressions() > 0
				? round1((v.surveyCompletions() * 100.0) / v.impressions())
				: 0.0;
		double googlePct = v.impressions() > 0
				? round1((v.googleClicks() * 100.0) / v.impressions())
				: 0.0;
		return new AbTestVariantDto(
				v.id(),
				v.variantKey(),
				v.trafficWeight(),
				v.headlineText(),
				v.ctaText(),
				v.bannerImageUrl(),
				v.buttonPosition(),
				v.impressions(),
				v.surveyCompletions(),
				v.googleClicks(),
				completionPct,
				googlePct);
	}

	private static double round1(double v) {
		return Math.round(v * 10.0) / 10.0;
	}

	private MembershipRow requireMembership(String token, UUID userId, UUID businessId) {
		if (businessId == null) {
			throw new ApiException(HttpStatus.BAD_REQUEST, "BUSINESS_ID_REQUIRED", "Thiếu mã doanh nghiệp.");
		}
		return accountRepository.findActiveMemberships(token, userId).stream()
				.filter(m -> businessId.equals(m.businessId()))
				.findFirst()
				.orElseThrow(() -> new ApiException(HttpStatus.FORBIDDEN, "FORBIDDEN",
						"Bạn không có quyền truy cập doanh nghiệp này."));
	}

	private MembershipRow requireManager(String token, UUID userId, UUID businessId) {
		MembershipRow m = requireMembership(token, userId, businessId);
		if (!canManage(m)) {
			throw new ApiException(HttpStatus.FORBIDDEN, "FORBIDDEN",
					"Chỉ Chủ cơ sở hoặc Quản lý chi nhánh mới được cấu hình A/B test phễu.");
		}
		return m;
	}

	private static boolean canManage(MembershipRow membership) {
		String role = membership.roleName();
		return role != null && MANAGER_ROLES.contains(role.toUpperCase(Locale.ROOT));
	}

	private static boolean isBusinessWideRole(String roleName) {
		return "OWNER".equalsIgnoreCase(roleName)
				|| "SUPPORT_READONLY".equalsIgnoreCase(roleName)
				|| "PLATFORM_ADMIN".equalsIgnoreCase(roleName);
	}

	private void verifyBranchAccess(String token, UUID businessId, UUID branchId) {
		if (branchId == null) {
			return;
		}
		BranchRow branch = accountRepository.findBranch(token, branchId)
				.orElseThrow(() -> ApiException.notFound("BRANCH_NOT_FOUND", "Không tìm thấy chi nhánh."));
		if (!businessId.equals(branch.businessId())) {
			throw new ApiException(HttpStatus.FORBIDDEN, "BRANCH_FORBIDDEN", "Chi nhánh không thuộc cơ sở này.");
		}
	}

	private Set<UUID> allowedBranchIds(String token, UUID businessId) {
		return accountRepository.findBranches(token, businessId).stream()
				.map(BranchRow::id)
				.collect(Collectors.toSet());
	}

	private UUID resolveBranchForMutation(String token, MembershipRow membership, UUID businessId, UUID requestedBranchId) {
		if (requestedBranchId != null) {
			verifyBranchAccess(token, businessId, requestedBranchId);
			return requestedBranchId;
		}
		if (isBusinessWideRole(membership.roleName())) {
			return null;
		}
		List<BranchRow> assigned = accountRepository.findBranches(token, businessId);
		if (assigned.size() == 1) {
			return assigned.get(0).id();
		}
		if (assigned.isEmpty()) {
			throw new ApiException(HttpStatus.FORBIDDEN, "BRANCH_FORBIDDEN",
					"Bạn chưa được phân quyền chi nhánh nào để tạo thử nghiệm A/B.");
		}
		throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, "BRANCH_REQUIRED",
				"Vui lòng chọn chi nhánh áp dụng thử nghiệm A/B.");
	}

	private void verifyTestBranchAccess(String token, MembershipRow membership, UUID businessId, UUID testBranchId) {
		if (isBusinessWideRole(membership.roleName())) {
			return;
		}
		if (testBranchId != null) {
			verifyBranchAccess(token, businessId, testBranchId);
			return;
		}
		throw new ApiException(HttpStatus.FORBIDDEN, "BRANCH_FORBIDDEN",
				"Chỉ Chủ cơ sở mới được thao tác thử nghiệm A/B áp dụng toàn cơ sở.");
	}

	private record ValidatedExperiment(
			UUID branchId,
			String name,
			String status,
			VariantRow varA,
			VariantRow varB) {
	}
}
