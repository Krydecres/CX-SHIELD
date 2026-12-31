package com.cxshield.backend.retention;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.io.ByteArrayInputStream;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import com.cxshield.backend.account.AccountRepository;
import com.cxshield.backend.account.AccountRepository.BranchRow;
import com.cxshield.backend.account.AccountRepository.BusinessRow;
import com.cxshield.backend.account.AccountRepository.MembershipRow;
import com.cxshield.backend.account.AccountRepository.RoleRef;
import com.cxshield.backend.common.ApiException;
import com.cxshield.backend.retention.RetentionCampaignDtos.ExecuteCampaignResponse;
import com.cxshield.backend.retention.RetentionCampaignDtos.RetentionCampaignDto;
import com.cxshield.backend.retention.RetentionCampaignDtos.RetentionCampaignListResponse;
import com.cxshield.backend.retention.RetentionCampaignDtos.UpsertRetentionCampaignRequest;
import com.cxshield.backend.retention.RetentionCampaignRepository.CustomerCandidateRow;

class RetentionCampaignServiceTest {

	private AccountRepository accountRepository;
	private RetentionCampaignRepository repository;
	private RetentionCampaignService service;

	private UUID ownerId;
	private UUID staffId;
	private UUID businessId;

	@BeforeEach
	void setUp() {
		accountRepository = mock(AccountRepository.class);
		repository = new RetentionCampaignRepository();
		service = new RetentionCampaignService(accountRepository, repository);

		ownerId = UUID.randomUUID();
		staffId = UUID.randomUUID();
		businessId = UUID.randomUUID();

		BusinessRow business = new BusinessRow(businessId, "Highland Coffee", "Highland Coffee Q1", "FNB",
				"0901234567", null, "#1E40AF");
		when(accountRepository.findActiveMemberships("owner-token", ownerId))
				.thenReturn(List.of(new MembershipRow(UUID.randomUUID(), businessId, "ACTIVE",
						new RoleRef("OWNER"), business)));
		when(accountRepository.findActiveMemberships("staff-token", staffId))
				.thenReturn(List.of(new MembershipRow(UUID.randomUUID(), businessId, "ACTIVE",
						new RoleRef("STAFF"), business)));
	}

	@Test
	void ownerCanCrudRetentionCampaignAndValidateInvalidInput() {
		RetentionCampaignListResponse initial = service.list("owner-token", ownerId, businessId, null);
		assertThat(initial.items()).hasSize(3);
		assertThat(initial.canManage()).isTrue();

		RetentionCampaignDto created = service.create("owner-token", ownerId, businessId,
				new UpsertRetentionCampaignRequest(
						null,
						"Chăm sóc khách VIP 45 ngày",
						RetentionCampaignDtos.TRIGGER_INACTIVE_30_DAYS,
						45,
						RetentionCampaignDtos.CHANNEL_ZALO_OA,
						"Chào {customer_name}, quay lại {brand_name} nhận mã {voucher_code} nhé!",
						null,
						"Voucher giảm 25%",
						true));
		assertThat(created.id()).isNotNull();
		assertThat(created.triggerDays()).isEqualTo(45);
		assertThat(created.channel()).isEqualTo("ZALO_OA");

		RetentionCampaignDto updated = service.update("owner-token", ownerId, businessId, created.id(),
				new UpsertRetentionCampaignRequest(
						null,
						"Chăm sóc khách VIP 60 ngày",
						RetentionCampaignDtos.TRIGGER_INACTIVE_30_DAYS,
						60,
						RetentionCampaignDtos.CHANNEL_SMS,
						"Chào {customer_name}, đã 60 ngày rồi! Dùng {voucher_code} tại {brand_name}.",
						null,
						"Voucher 100k",
						false));
		assertThat(updated.name()).isEqualTo("Chăm sóc khách VIP 60 ngày");
		assertThat(updated.enabled()).isFalse();

		service.delete("owner-token", ownerId, businessId, created.id());
		assertThat(service.list("owner-token", ownerId, businessId, null).items()).hasSize(3);

		// Validation error: invalid channel + short template + triggerDays out of range
		assertThatThrownBy(() -> service.create("owner-token", ownerId, businessId,
				new UpsertRetentionCampaignRequest(
						null, "", "UNKNOWN", 2, "EMAIL", "ngắn", null, null, true)))
				.isInstanceOf(ApiException.class)
				.satisfies(ex -> assertThat(((ApiException) ex).getStatus()).isEqualTo(HttpStatus.UNPROCESSABLE_ENTITY));
	}

	@Test
	void staffCanReadAndDryRunButCannotMutateOrSendRealCampaign() {
		RetentionCampaignListResponse list = service.list("staff-token", staffId, businessId, null);
		assertThat(list.canManage()).isFalse();
		UUID firstId = list.items().getFirst().id();

		ExecuteCampaignResponse preview = service.execute("staff-token", staffId, businessId, firstId, true);
		assertThat(preview.dryRun()).isTrue();
		assertThat(preview.sentCount()).isZero();

		assertThatThrownBy(() -> service.create("staff-token", staffId, businessId,
				new UpsertRetentionCampaignRequest(
						null, "Test", RetentionCampaignDtos.TRIGGER_BIRTHDAY, 0,
						RetentionCampaignDtos.CHANNEL_SMS, "Chúc mừng sinh nhật {customer_name}!", null, null, true)))
				.isInstanceOf(ApiException.class)
				.satisfies(ex -> assertThat(((ApiException) ex).getStatus()).isEqualTo(HttpStatus.FORBIDDEN));

		assertThatThrownBy(() -> service.execute("staff-token", staffId, businessId, firstId, false))
				.isInstanceOf(ApiException.class)
				.satisfies(ex -> assertThat(((ApiException) ex).getStatus()).isEqualTo(HttpStatus.FORBIDDEN));
	}

	@Test
	void executeMatchesAllThreeTriggersAndUpdatesStats() {
		Instant now = Instant.now();
		LocalDate today = LocalDate.now(java.time.ZoneId.of("Asia/Ho_Chi_Minh"));
		repository.seedCandidatesForTest(businessId, List.of(
				new CustomerCandidateRow(UUID.randomUUID(), "Lan Sinh Nhật", "0901000111", "PROMOTERS",
						now.minus(3, ChronoUnit.DAYS), today, "BDAY-99", now.plus(10, ChronoUnit.DAYS)),
				new CustomerCandidateRow(UUID.randomUUID(), "Hùng Lâu Chưa Ghé", "0901000222", "DETRACTORS",
						now.minus(35, ChronoUnit.DAYS), today.plusDays(60), "BACK-30", now.plus(15, ChronoUnit.DAYS)),
				new CustomerCandidateRow(UUID.randomUUID(), "Mai Sắp Hết Hạn", "0901000333", "PROMOTERS",
						now.minus(4, ChronoUnit.DAYS), today.plusDays(80), "EXP-3D", now.plus(2, ChronoUnit.DAYS))
		));

		List<RetentionCampaignDto> campaigns = service.list("owner-token", ownerId, businessId, null).items();
		RetentionCampaignDto birthday = campaigns.stream()
				.filter(c -> RetentionCampaignDtos.TRIGGER_BIRTHDAY.equals(c.triggerType())).findFirst().orElseThrow();
		RetentionCampaignDto inactive = campaigns.stream()
				.filter(c -> RetentionCampaignDtos.TRIGGER_INACTIVE_30_DAYS.equals(c.triggerType())).findFirst().orElseThrow();
		RetentionCampaignDto expiring = campaigns.stream()
				.filter(c -> RetentionCampaignDtos.TRIGGER_VOUCHER_EXPIRING_3_DAYS.equals(c.triggerType())).findFirst().orElseThrow();

		ExecuteCampaignResponse bRes = service.execute("owner-token", ownerId, businessId, birthday.id(), false);
		assertThat(bRes.matchedCount()).isEqualTo(1);
		assertThat(bRes.sentCount()).isEqualTo(1);
		assertThat(bRes.recipients().getFirst().customerName()).isEqualTo("Lan Sinh Nhật");
		assertThat(bRes.recipients().getFirst().renderedMessage()).contains("Lan Sinh Nhật", "Highland Coffee Q1", "BDAY-99");

		ExecuteCampaignResponse iRes = service.execute("owner-token", ownerId, businessId, inactive.id(), true);
		assertThat(iRes.matchedCount()).isEqualTo(1);
		assertThat(iRes.recipients().getFirst().customerName()).isEqualTo("Hùng Lâu Chưa Ghé");

		ExecuteCampaignResponse eRes = service.execute("owner-token", ownerId, businessId, expiring.id(), true);
		assertThat(eRes.matchedCount()).isEqualTo(1);
		assertThat(eRes.recipients().getFirst().customerName()).isEqualTo("Mai Sắp Hết Hạn");
	}

	@Test
	void exportExcelGeneratesValidXlsxWithTwoSheets() throws Exception {
		byte[] bytes = service.exportExcel("owner-token", ownerId, businessId, null);
		assertThat(bytes).isNotEmpty();

		try (XSSFWorkbook wb = new XSSFWorkbook(new ByteArrayInputStream(bytes))) {
			assertThat(wb.getNumberOfSheets()).isEqualTo(2);
			assertThat(wb.getSheetName(0)).isEqualTo("KichBanChamSoc");
			assertThat(wb.getSheetName(1)).isEqualTo("KhachHangDuDieuKien");
			assertThat(wb.getSheetAt(0).getPhysicalNumberOfRows()).isGreaterThanOrEqualTo(4);
			assertThat(wb.getSheetAt(1).getPhysicalNumberOfRows()).isGreaterThanOrEqualTo(2);
		}
	}

	@Test
	void branchManagerCannotAccessOrMutateAnotherBranchCampaigns() {
		UUID bmId = UUID.randomUUID();
		UUID br1 = UUID.randomUUID();
		UUID br2 = UUID.randomUUID();
		String bmToken = "bm-br1-token";

		BusinessRow business = new BusinessRow(businessId, "Highland Coffee", "Highland Coffee Q1", "FNB",
				"0901234567", null, "#1E40AF");
		BranchRow br1Row = new BranchRow(br1, businessId, "BR1", "Chi nhánh 1", null, null, "ACTIVE", null);
		BranchRow br2Row = new BranchRow(br2, businessId, "BR2", "Chi nhánh 2", null, null, "ACTIVE", null);

		when(accountRepository.findActiveMemberships(bmToken, bmId))
				.thenReturn(List.of(new MembershipRow(UUID.randomUUID(), businessId, "ACTIVE",
						new RoleRef("BRANCH_MANAGER"), business)));
		when(accountRepository.findBranches(bmToken, businessId)).thenReturn(List.of(br1Row));
		when(accountRepository.findBranch(bmToken, br1)).thenReturn(Optional.of(br1Row));
		when(accountRepository.findBranch(bmToken, br2)).thenReturn(Optional.empty());
		when(accountRepository.findBranch("owner-token", br2)).thenReturn(Optional.of(br2Row));

		// OWNER tạo kịch bản cho BR2
		RetentionCampaignDto br2Campaign = service.create("owner-token", ownerId, businessId,
				new UpsertRetentionCampaignRequest(
						br2, "Kịch bản riêng BR2", RetentionCampaignDtos.TRIGGER_INACTIVE_30_DAYS, 30,
						RetentionCampaignDtos.CHANNEL_SMS, "Chào {customer_name}, mời quay lại BR2!", null, null, true));

		// BRANCH_MANAGER của BR1 tạo/xem/chạy/sửa/xóa/export cho BR2 -> bị chặn 404 BRANCH_NOT_FOUND
		assertThatThrownBy(() -> service.create(bmToken, bmId, businessId,
				new UpsertRetentionCampaignRequest(
						br2, "Tạo chéo BR2", RetentionCampaignDtos.TRIGGER_INACTIVE_30_DAYS, 30,
						RetentionCampaignDtos.CHANNEL_SMS, "Chào {customer_name}, mời quay lại BR2!", null, null, true)))
				.isInstanceOfSatisfying(ApiException.class, ex -> assertThat(ex.getStatus()).isEqualTo(HttpStatus.NOT_FOUND));

		assertThatThrownBy(() -> service.list(bmToken, bmId, businessId, br2))
				.isInstanceOfSatisfying(ApiException.class, ex -> assertThat(ex.getStatus()).isEqualTo(HttpStatus.NOT_FOUND));

		assertThatThrownBy(() -> service.execute(bmToken, bmId, businessId, br2Campaign.id(), true))
				.isInstanceOfSatisfying(ApiException.class, ex -> assertThat(ex.getStatus()).isEqualTo(HttpStatus.NOT_FOUND));

		assertThatThrownBy(() -> service.delete(bmToken, bmId, businessId, br2Campaign.id()))
				.isInstanceOfSatisfying(ApiException.class, ex -> assertThat(ex.getStatus()).isEqualTo(HttpStatus.NOT_FOUND));

		assertThatThrownBy(() -> service.exportExcel(bmToken, bmId, businessId, br2))
				.isInstanceOfSatisfying(ApiException.class, ex -> assertThat(ex.getStatus()).isEqualTo(HttpStatus.NOT_FOUND));

		// Danh sách không truyền branchId của BR1 manager không chứa kịch bản BR2
		assertThat(service.list(bmToken, bmId, businessId, null).items())
				.extracting(RetentionCampaignDto::id)
				.doesNotContain(br2Campaign.id());

		// Tạo & quản lý kịch bản của chính BR1 vẫn hoạt động bình thường
		RetentionCampaignDto br1Campaign = service.create(bmToken, bmId, businessId,
				new UpsertRetentionCampaignRequest(
						br1, "Kịch bản riêng BR1", RetentionCampaignDtos.TRIGGER_INACTIVE_30_DAYS, 30,
						RetentionCampaignDtos.CHANNEL_SMS, "Chào {customer_name}, mời quay lại BR1!", null, null, true));
		assertThat(br1Campaign.branchId()).isEqualTo(br1);
		service.delete(bmToken, bmId, businessId, br1Campaign.id());
	}
}
