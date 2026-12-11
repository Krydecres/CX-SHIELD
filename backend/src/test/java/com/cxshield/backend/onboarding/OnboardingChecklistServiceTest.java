package com.cxshield.backend.onboarding;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.cxshield.backend.account.AccountRepository;
import com.cxshield.backend.account.AccountRepository.BusinessRow;
import com.cxshield.backend.account.AccountRepository.MembershipRow;
import com.cxshield.backend.account.AccountRepository.RoleRef;
import com.cxshield.backend.common.ApiException;
import com.cxshield.backend.onboarding.OnboardingChecklistService.ChecklistResponse;

@ExtendWith(MockitoExtension.class)
class OnboardingChecklistServiceTest {

	@Mock
	private AccountRepository accountRepository;

	private OnboardingChecklistService service;
	private final UUID userId = UUID.randomUUID();
	private final UUID businessId = UUID.randomUUID();
	private final String token = "jwt";

	@BeforeEach
	void setUp() {
		service = new OnboardingChecklistService(new OnboardingChecklistRepository(null, true), accountRepository,
				Clock.fixed(Instant.parse("2026-12-08T12:00:00Z"), ZoneOffset.UTC));
	}

	private void mockMembership(String role) {
		when(accountRepository.findActiveMemberships(token, userId)).thenReturn(List.of(new MembershipRow(
				UUID.randomUUID(), businessId, "ACTIVE", new RoleRef(role),
				new BusinessRow(businessId, "Maison", "Maison Coffee", "F&B", "0901234567", null, "#1E40AF"))));
	}

	@Test
	void seedsDefaultStepsAndTracksProgress() {
		mockMembership("OWNER");
		ChecklistResponse initial = service.getChecklist(token, userId, businessId);
		assertThat(initial.total()).isEqualTo(9);
		assertThat(initial.percent()).isZero();
		assertThat(initial.steps().get(0).stepCode()).isEqualTo("place");
		assertThat(initial.steps().get(0).screenCode()).isEqualTo("D3-05");
		assertThat(initial.steps().get(0).targetPath()).isEqualTo("/funnel/google-place");
		assertThat(initial.steps().get(0).targetLabel()).isEqualTo("Lưu Place ID");

		var step = initial.steps().get(0);
		ChecklistResponse done = service.markStep(token, userId, businessId, step.id(), false);
		assertThat(done.completed()).isEqualTo(1);
		assertThat(done.percent()).isEqualTo(11);
		assertThat(done.steps().get(0).completedAt()).isNotNull();

		ChecklistResponse skipped = service.markStep(token, userId, businessId, initial.steps().get(1).id(), true);
		assertThat(skipped.completed()).isEqualTo(2);
		assertThat(skipped.steps().get(1).skippedAt()).isNotNull();
	}

	@Test
	void nonMemberCannotReadChecklist() {
		when(accountRepository.findActiveMemberships(token, userId)).thenReturn(List.of());
		assertThatThrownBy(() -> service.getChecklist(token, userId, businessId))
			.hasMessageContaining("Không tìm thấy cơ sở");
	}

	// SCRUM-593: bước bắt buộc không được bỏ qua, và không được tính là hoàn thành.
	@Test
	void requiredStepCannotBeSkipped() {
		mockMembership("OWNER");
		ChecklistResponse initial = service.getChecklist(token, userId, businessId);
		var requiredStep = initial.steps().stream().filter(s -> s.required()).findFirst().orElseThrow();
		assertThat(requiredStep.stepCode()).isIn("place", "alert");

		assertThatThrownBy(
				() -> service.markStep(token, userId, businessId, requiredStep.id(), true))
			.isInstanceOf(ApiException.class)
			.hasMessageContaining("bắt buộc");

		ChecklistResponse after = service.getChecklist(token, userId, businessId);
		assertThat(after.completed()).isZero();
		assertThat(after.percent()).isZero();
		assertThat(after.finished()).isFalse();
	}

	@Test
	void requiredStepCanStillBeCompleted() {
		mockMembership("OWNER");
		ChecklistResponse initial = service.getChecklist(token, userId, businessId);
		var requiredStep = initial.steps().stream().filter(s -> s.required()).findFirst().orElseThrow();

		ChecklistResponse done = service.markStep(token, userId, businessId, requiredStep.id(), false);

		assertThat(done.completed()).isEqualTo(1);
	}

	@Test
	void optionalStepCanBeSkippedAndCountsAsDone() {
		mockMembership("OWNER");
		ChecklistResponse initial = service.getChecklist(token, userId, businessId);
		var optionalStep = initial.steps().stream().filter(s -> !s.required()).findFirst().orElseThrow();

		ChecklistResponse skipped = service.markStep(token, userId, businessId, optionalStep.id(), true);

		assertThat(skipped.completed()).isEqualTo(1);
		assertThat(skipped.steps().stream().filter(s -> s.id().equals(optionalStep.id())).findFirst()
			.orElseThrow().skippedAt()).isNotNull();
	}

	// SCRUM-594: STAFF/CASHIER chỉ được xem tiến độ, không được đánh dấu hay đặt lại.
	@Test
	void staffCannotResetChecklist() {
		mockMembership("OWNER");
		ChecklistResponse initial = service.getChecklist(token, userId, businessId);
		service.markStep(token, userId, businessId, initial.steps().getFirst().id(), false);

		mockMembership("STAFF");
		assertThatThrownBy(() -> service.reset(token, userId, businessId)).isInstanceOf(ApiException.class)
			.hasMessageContaining("chủ cơ sở hoặc quản lý chi nhánh");

		// Tiến độ của OWNER vẫn còn nguyên.
		mockMembership("OWNER");
		assertThat(service.getChecklist(token, userId, businessId).completed()).isEqualTo(1);
	}

	@Test
	void staffCannotMarkStep() {
		mockMembership("OWNER");
		ChecklistResponse initial = service.getChecklist(token, userId, businessId);

		mockMembership("STAFF");
		assertThatThrownBy(() -> service.markStep(token, userId, businessId, initial.steps().getFirst().id(), false))
			.isInstanceOf(ApiException.class)
			.hasMessageContaining("chủ cơ sở hoặc quản lý chi nhánh");
	}

	@Test
	void staffCanStillReadChecklist() {
		mockMembership("OWNER");
		service.getChecklist(token, userId, businessId);

		mockMembership("STAFF");
		assertThat(service.getChecklist(token, userId, businessId).total()).isEqualTo(9);
	}

	@Test
	void branchManagerCanMarkAndReset() {
		mockMembership("OWNER");
		ChecklistResponse initial = service.getChecklist(token, userId, businessId);

		mockMembership("BRANCH_MANAGER");
		assertThat(service.markStep(token, userId, businessId, initial.steps().getFirst().id(), false).completed())
			.isEqualTo(1);
		assertThat(service.reset(token, userId, businessId).completed()).isZero();
	}
}
