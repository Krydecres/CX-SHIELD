package com.cxshield.backend.abtest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import com.cxshield.backend.abtest.AbTestDtos.AbTestDto;
import com.cxshield.backend.abtest.AbTestDtos.AssignVariantResponse;
import com.cxshield.backend.abtest.AbTestDtos.UpsertAbTestRequest;
import com.cxshield.backend.abtest.AbTestDtos.VariantInputRequest;
import com.cxshield.backend.account.AccountRepository;
import com.cxshield.backend.account.AccountRepository.BranchRow;
import com.cxshield.backend.account.AccountRepository.BusinessRow;
import com.cxshield.backend.account.AccountRepository.MembershipRow;
import com.cxshield.backend.account.AccountRepository.RoleRef;
import com.cxshield.backend.common.ApiException;

class AbTestServiceTest {

	private AccountRepository accountRepository;
	private AbTestRepository repository;
	private AbTestService service;

	private UUID ownerId;
	private UUID staffId;
	private UUID businessId;

	@BeforeEach
	void setUp() {
		accountRepository = mock(AccountRepository.class);
		repository = new AbTestRepository();
		service = new AbTestService(accountRepository, repository);

		ownerId = UUID.randomUUID();
		staffId = UUID.randomUUID();
		businessId = UUID.randomUUID();

		BusinessRow biz = new BusinessRow(businessId, "Pizza 4P's", "Pizza 4P's", "FNB",
				"0909111222", null, "#1D4ED8");
		when(accountRepository.findActiveMemberships("owner-token", ownerId))
				.thenReturn(List.of(new MembershipRow(UUID.randomUUID(), businessId, "ACTIVE",
						new RoleRef("OWNER"), biz)));
		when(accountRepository.findActiveMemberships("staff-token", staffId))
				.thenReturn(List.of(new MembershipRow(UUID.randomUUID(), businessId, "ACTIVE",
						new RoleRef("STAFF"), biz)));
	}

	@Test
	void tracksParallelVariantsConversionRatesAndConcludesWinner() {
		// Pause seeded smoke experiment first so our new test becomes the active RUNNING one
		AbTestDto seeded = service.listTests("owner-token", ownerId, businessId).items().getFirst();
		assertThat(seeded.recommendedWinner()).isEqualTo("B");
		assertThat(seeded.variantB().completionRatePct()).isEqualTo(78.0);
		assertThat(seeded.variantB().googleCtrPct()).isEqualTo(37.0);
		service.selectWinner("owner-token", ownerId, businessId, seeded.id(), "B");

		AbTestDto created = service.createTest("owner-token", ownerId, businessId, new UpsertAbTestRequest(
				null,
				"So sánh vị trí nút TOP vs STICKY_BOTTOM",
				"RUNNING",
				new VariantInputRequest(50, "Cảm nhận bữa tối hôm nay của bạn?", "Đánh giá ngay", null, "TOP"),
				new VariantInputRequest(50, "Nhận kem tráng miệng miễn phí khi đánh giá!", "Nhận quà & Đánh giá",
						"https://img.example/gelato.png", "STICKY_BOTTOM")));

		AssignVariantResponse assigned = service.assignPublicVariant(businessId, "visitor-123").orElseThrow();
		assertThat(assigned.testId()).isEqualTo(created.id());
		assertThat(assigned.assignedVariant().impressions()).isEqualTo(1);

		service.recordPublicEvent(assigned.assignedVariant().id(), "SURVEY_COMPLETED");
		var afterClick = service.recordPublicEvent(assigned.assignedVariant().id(), "GOOGLE_CLICKED");
		assertThat(afterClick.completionRatePct()).isEqualTo(100.0);
		assertThat(afterClick.googleCtrPct()).isEqualTo(100.0);

		AbTestDto concluded = service.selectWinner("owner-token", ownerId, businessId, created.id(), "A");
		assertThat(concluded.status()).isEqualTo("CONCLUDED");
		assertThat(concluded.winnerVariantKey()).isEqualTo("A");
	}

	@Test
	void validatesTrafficSplitButtonPositionAndBlocksStaffMutations() {
		assertThatThrownBy(() -> service.createTest("staff-token", staffId, businessId, new UpsertAbTestRequest(
				null,
				"Test STAFF",
				"RUNNING",
				new VariantInputRequest(50, "Lời mời bản A hợp lệ", "Bấm A", null, "BOTTOM"),
				new VariantInputRequest(50, "Lời mời bản B hợp lệ", "Bấm B", null, "BOTTOM"))))
				.isInstanceOf(ApiException.class)
				.satisfies(ex -> assertThat(((ApiException) ex).getStatus()).isEqualTo(HttpStatus.FORBIDDEN));

		// Weights 60 + 60 != 100 -> 422
		assertThatThrownBy(() -> service.createTest("owner-token", ownerId, businessId, new UpsertAbTestRequest(
				null,
				"Sai tỷ lệ",
				"RUNNING",
				new VariantInputRequest(60, "Lời mời bản A hợp lệ", "Bấm A", null, "BOTTOM"),
				new VariantInputRequest(60, "Lời mời bản B hợp lệ", "Bấm B", null, "BOTTOM"))))
				.isInstanceOf(ApiException.class)
				.satisfies(ex -> assertThat(((ApiException) ex).getStatus()).isEqualTo(HttpStatus.UNPROCESSABLE_ENTITY));

		// Invalid button position -> 422
		assertThatThrownBy(() -> service.createTest("owner-token", ownerId, businessId, new UpsertAbTestRequest(
				null,
				"Sai vị trí nút",
				"RUNNING",
				new VariantInputRequest(50, "Lời mời bản A hợp lệ", "Bấm A", null, "FLOATING_LEFT"),
				new VariantInputRequest(50, "Lời mời bản B hợp lệ", "Bấm B", null, "BOTTOM"))))
				.isInstanceOf(ApiException.class)
				.satisfies(ex -> assertThat(((ApiException) ex).getStatus()).isEqualTo(HttpStatus.UNPROCESSABLE_ENTITY));
	}

	@Test
	void branchManagerCannotCreateViewSelectWinnerOrDeleteAnotherBranchAbTest() {
		UUID bmId = UUID.randomUUID();
		UUID br1 = UUID.randomUUID();
		UUID br2 = UUID.randomUUID();
		String bmToken = "bm-br1-token";

		BusinessRow biz = new BusinessRow(businessId, "Pizza 4P's", "Pizza 4P's", "FNB",
				"0909111222", null, "#1D4ED8");
		BranchRow br1Row = new BranchRow(br1, businessId, "BR1", "Chi nhánh 1", null, null, "ACTIVE", null);
		BranchRow br2Row = new BranchRow(br2, businessId, "BR2", "Chi nhánh 2", null, null, "ACTIVE", null);

		when(accountRepository.findActiveMemberships(bmToken, bmId))
				.thenReturn(List.of(new MembershipRow(UUID.randomUUID(), businessId, "ACTIVE",
						new RoleRef("BRANCH_MANAGER"), biz)));
		when(accountRepository.findBranches(bmToken, businessId)).thenReturn(List.of(br1Row));
		when(accountRepository.findBranch(bmToken, br1)).thenReturn(Optional.of(br1Row));
		when(accountRepository.findBranch(bmToken, br2)).thenReturn(Optional.empty());
		when(accountRepository.findBranch("owner-token", br2)).thenReturn(Optional.of(br2Row));

		VariantInputRequest varA = new VariantInputRequest(50, "Lời mời bản A hợp lệ", "Bấm A", null, "BOTTOM");
		VariantInputRequest varB = new VariantInputRequest(50, "Lời mời bản B hợp lệ", "Bấm B", null, "TOP");

		// OWNER tạo A/B test thuộc BR2
		AbTestDto br2Test = service.createTest("owner-token", ownerId, businessId,
				new UpsertAbTestRequest(br2, "Test riêng BR2", "RUNNING", varA, varB));

		// BRANCH_MANAGER của BR1 tạo/sửa/chốt/xóa cho BR2 -> bị chặn 404 BRANCH_NOT_FOUND
		assertThatThrownBy(() -> service.createTest(bmToken, bmId, businessId,
				new UpsertAbTestRequest(br2, "Tạo chéo BR2", "RUNNING", varA, varB)))
				.isInstanceOfSatisfying(ApiException.class, ex -> assertThat(ex.getStatus()).isEqualTo(HttpStatus.NOT_FOUND));

		assertThatThrownBy(() -> service.updateTest(bmToken, bmId, businessId, br2Test.id(),
				new UpsertAbTestRequest(br2, "Sửa chéo BR2", "PAUSED", varA, varB)))
				.isInstanceOfSatisfying(ApiException.class, ex -> assertThat(ex.getStatus()).isEqualTo(HttpStatus.NOT_FOUND));

		assertThatThrownBy(() -> service.selectWinner(bmToken, bmId, businessId, br2Test.id(), "A"))
				.isInstanceOfSatisfying(ApiException.class, ex -> assertThat(ex.getStatus()).isEqualTo(HttpStatus.NOT_FOUND));

		assertThatThrownBy(() -> service.deleteTest(bmToken, bmId, businessId, br2Test.id()))
				.isInstanceOfSatisfying(ApiException.class, ex -> assertThat(ex.getStatus()).isEqualTo(HttpStatus.NOT_FOUND));

		// Danh sách của BR1 manager không lộ A/B test thuộc BR2
		assertThat(service.listTests(bmToken, bmId, businessId).items())
				.extracting(AbTestDto::id)
				.doesNotContain(br2Test.id());

		// Tạo, chốt thắng và xóa A/B test của chính BR1 hoạt động bình thường
		AbTestDto br1Test = service.createTest(bmToken, bmId, businessId,
				new UpsertAbTestRequest(br1, "Test riêng BR1", "RUNNING", varA, varB));
		assertThat(br1Test.branchId()).isEqualTo(br1);
		AbTestDto won = service.selectWinner(bmToken, bmId, businessId, br1Test.id(), "A");
		assertThat(won.winnerVariantKey()).isEqualTo("A");
		service.deleteTest(bmToken, bmId, businessId, br1Test.id());
	}
}
