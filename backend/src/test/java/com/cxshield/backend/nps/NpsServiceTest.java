package com.cxshield.backend.nps;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import com.cxshield.backend.account.AccountRepository;
import com.cxshield.backend.account.AccountRepository.BusinessRow;
import com.cxshield.backend.account.AccountRepository.MembershipRow;
import com.cxshield.backend.account.AccountRepository.RoleRef;
import com.cxshield.backend.common.ApiException;
import com.cxshield.backend.nps.NpsDtos.NpsAnalyticsResponse;
import com.cxshield.backend.nps.NpsDtos.SubmitNpsRequest;
import com.cxshield.backend.nps.NpsDtos.SubmitNpsResponse;
import com.cxshield.backend.nps.NpsDtos.UpdateNpsSettingsRequest;
import com.cxshield.backend.nps.NpsRepository.ResponseRow;

class NpsServiceTest {

	private AccountRepository accountRepository;
	private NpsRepository repository;
	private NpsService service;

	private UUID ownerId;
	private UUID staffId;
	private UUID businessId;

	@BeforeEach
	void setUp() {
		accountRepository = mock(AccountRepository.class);
		repository = new NpsRepository();
		service = new NpsService(accountRepository, repository);

		ownerId = UUID.randomUUID();
		staffId = UUID.randomUUID();
		businessId = UUID.randomUUID();

		BusinessRow biz = new BusinessRow(businessId, "The Coffee House", "The Coffee House", "FNB",
				"0909888777", null, "#D97706");
		when(accountRepository.findActiveMemberships("owner-token", ownerId))
				.thenReturn(List.of(new MembershipRow(UUID.randomUUID(), businessId, "ACTIVE",
						new RoleRef("OWNER"), biz)));
		when(accountRepository.findActiveMemberships("staff-token", staffId))
				.thenReturn(List.of(new MembershipRow(UUID.randomUUID(), businessId, "ACTIVE",
						new RoleRef("STAFF"), biz)));
	}

	@Test
	void computesNpsByBranchAndPeriodAlongsideCsatAndPeriodDelta() {
		Instant now = Instant.now();
		UUID br1 = UUID.randomUUID();
		UUID br2 = UUID.randomUUID();

		repository.clearAndSeedForTest(businessId, List.of(
				// Current 30d: 2 Promoters (10, 9), 1 Passive (8), 1 Detractor (3) => NPS = (2 - 1)/4 * 100 = +25
				new ResponseRow(UUID.randomUUID(), businessId, br1, "Chi nhánh Q1", "A", null,
						10, 5, "PROMOTER", null, now.minus(2, ChronoUnit.DAYS)),
				new ResponseRow(UUID.randomUUID(), businessId, br1, "Chi nhánh Q1", "B", null,
						9, 5, "PROMOTER", null, now.minus(4, ChronoUnit.DAYS)),
				new ResponseRow(UUID.randomUUID(), businessId, br2, "Chi nhánh Q3", "C", null,
						8, 4, "PASSIVE", null, now.minus(5, ChronoUnit.DAYS)),
				new ResponseRow(UUID.randomUUID(), businessId, br2, "Chi nhánh Q3", "D", null,
						3, 2, "DETRACTOR", null, now.minus(6, ChronoUnit.DAYS)),
				// Previous period (40d ago): 1 Detractor => prev NPS = -100, delta = +125
				new ResponseRow(UUID.randomUUID(), businessId, br1, "Chi nhánh Q1", "E", null,
						2, 1, "DETRACTOR", null, now.minus(40, ChronoUnit.DAYS))
		));

		NpsAnalyticsResponse res = service.getAnalytics("owner-token", ownerId, businessId, 30, null);
		assertThat(res.npsScore()).isEqualTo(25);
		assertThat(res.previousNpsScore()).isEqualTo(-100);
		assertThat(res.deltaNps()).isEqualTo(125);
		assertThat(res.promoters()).isEqualTo(2);
		assertThat(res.passives()).isEqualTo(1);
		assertThat(res.detractors()).isEqualTo(1);
		assertThat(res.avgCsat()).isEqualTo(4.0);
		assertThat(res.branches()).hasSize(2);
		// Branch Q1 has 2 promoters => NPS 100; Branch Q3 has 1 passive + 1 detractor => NPS -50
		assertThat(res.branches().get(0).branchName()).isEqualTo("Chi nhánh Q1");
		assertThat(res.branches().get(0).npsScore()).isEqualTo(100);
		assertThat(res.branches().get(1).npsScore()).isEqualTo(-50);
	}

	@Test
	void classifiesSubmittedScoresAndEnforcesToggleAndRbac() {
		SubmitNpsResponse promoter = service.submitPublicResponse(businessId,
				new SubmitNpsRequest(null, "Q1", "Khách 1", "0901", 9, 5, "Rất tốt"));
		assertThat(promoter.segment()).isEqualTo("PROMOTER");

		SubmitNpsResponse passive = service.submitPublicResponse(businessId,
				new SubmitNpsRequest(null, "Q1", "Khách 2", "0902", 7, 4, "Ổn"));
		assertThat(passive.segment()).isEqualTo("PASSIVE");

		SubmitNpsResponse detractor = service.submitPublicResponse(businessId,
				new SubmitNpsRequest(null, "Q1", "Khách 3", "0903", 6, 2, "Chậm"));
		assertThat(detractor.segment()).isEqualTo("DETRACTOR");

		// Invalid score 11 -> 422
		assertThatThrownBy(() -> service.submitPublicResponse(businessId,
				new SubmitNpsRequest(null, "Q1", "Khách", null, 11, 5, null)))
				.isInstanceOf(ApiException.class)
				.satisfies(ex -> assertThat(((ApiException) ex).getStatus()).isEqualTo(HttpStatus.UNPROCESSABLE_ENTITY));

		// STAFF cannot disable NPS -> 403
		assertThatThrownBy(() -> service.updateSettings("staff-token", staffId, businessId,
				new UpdateNpsSettingsRequest(false, null)))
				.isInstanceOf(ApiException.class)
				.satisfies(ex -> assertThat(((ApiException) ex).getStatus()).isEqualTo(HttpStatus.FORBIDDEN));

		// OWNER disables NPS -> public submission blocked with 422
		service.updateSettings("owner-token", ownerId, businessId, new UpdateNpsSettingsRequest(false, null));
		assertThatThrownBy(() -> service.submitPublicResponse(businessId,
				new SubmitNpsRequest(null, "Q1", "Khách", null, 10, 5, null)))
				.isInstanceOf(ApiException.class)
				.satisfies(ex -> assertThat(((ApiException) ex).getStatus()).isEqualTo(HttpStatus.UNPROCESSABLE_ENTITY));
	}
}
