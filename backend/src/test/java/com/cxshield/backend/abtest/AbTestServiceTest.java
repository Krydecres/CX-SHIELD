package com.cxshield.backend.abtest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import com.cxshield.backend.abtest.AbTestDtos.AbTestDto;
import com.cxshield.backend.abtest.AbTestDtos.AssignVariantResponse;
import com.cxshield.backend.abtest.AbTestDtos.UpsertAbTestRequest;
import com.cxshield.backend.abtest.AbTestDtos.VariantInputRequest;
import com.cxshield.backend.account.AccountRepository;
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
}
