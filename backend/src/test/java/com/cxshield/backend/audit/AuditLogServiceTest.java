package com.cxshield.backend.audit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.io.ByteArrayInputStream;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpStatus;

import com.cxshield.backend.account.AccountRepository;
import com.cxshield.backend.account.AccountRepository.BranchRow;
import com.cxshield.backend.account.AccountRepository.BusinessRow;
import com.cxshield.backend.account.AccountRepository.MembershipRow;
import com.cxshield.backend.account.AccountRepository.RoleRef;
import com.cxshield.backend.audit.AuditLogRepository.ActorUserRef;
import com.cxshield.backend.audit.AuditLogRepository.AuditLogRow;
import com.cxshield.backend.audit.AuditLogRepository.BranchNameRef;
import com.cxshield.backend.audit.dto.AuditDtos.AuditLogFilter;
import com.cxshield.backend.audit.dto.AuditDtos.AuditLogPageResponse;
import com.cxshield.backend.common.ApiException;

class AuditLogServiceTest {

	private static final String TOKEN = "jwt-token";
	private static final UUID USER_ID = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");
	private static final UUID BUSINESS_ID = UUID.fromString("11111111-1111-1111-1111-111111111111");
	private static final UUID BRANCH_1 = UUID.fromString("22222222-2222-2222-2222-222222222222");
	private static final UUID OTHER_BRANCH = UUID.fromString("33333333-3333-3333-3333-333333333333");

	private AccountRepository accountRepository;
	private AuditLogRepository auditLogRepository;
	private AuditLogService service;

	@BeforeEach
	void setUp() {
		accountRepository = mock(AccountRepository.class);
		auditLogRepository = mock(AuditLogRepository.class);
		service = new AuditLogService(accountRepository, auditLogRepository);
	}

	@Test
	@SuppressWarnings("unchecked")
	void recordSanitizesSensitiveFields() {
		service.record(BUSINESS_ID, USER_ID, "OWNER", "CREATE", "MEMBERSHIP", "m-1", BRANCH_1,
				Map.of("password", "secret123", "name", "An"),
				Map.of("token", "abc", "nested", Map.of("api_key", "xyz", "role", "OWNER")), "Tạo mới");

		ArgumentCaptor<Map<String, Object>> captor = ArgumentCaptor.forClass(Map.class);
		verify(auditLogRepository).insertLog(captor.capture());

		Map<String, Object> body = captor.getValue();
		assertThat(body.get("business_id")).isEqualTo(BUSINESS_ID);
		assertThat(body.get("actor_user_id")).isEqualTo(USER_ID);
		assertThat(body.get("action")).isEqualTo("CREATE");

		Map<String, Object> before = (Map<String, Object>) body.get("before_data");
		Map<String, Object> after = (Map<String, Object>) body.get("after_data");
		assertThat(before.get("password")).isEqualTo("[REDACTED]");
		assertThat(before.get("name")).isEqualTo("An");
		assertThat(after.get("token")).isEqualTo("[REDACTED]");
		assertThat(((Map<String, Object>) after.get("nested")).get("api_key")).isEqualTo("[REDACTED]");
	}

	@Test
	void listLogsRejectsUnauthorizedRole() {
		when(accountRepository.findActiveMemberships(TOKEN, USER_ID))
			.thenReturn(List.of(membership("CS_STAFF")));

		assertThatThrownBy(() -> service.listLogs(TOKEN, USER_ID, BUSINESS_ID, null))
			.isInstanceOf(ApiException.class)
			.satisfies(ex -> assertThat(((ApiException) ex).getStatus()).isEqualTo(HttpStatus.FORBIDDEN));
	}

	@Test
	void listLogsAllowsOwnerToSeeAllBusinessLogs() {
		when(accountRepository.findActiveMemberships(TOKEN, USER_ID))
			.thenReturn(List.of(membership("OWNER")));
		when(auditLogRepository.findLogs(eq(TOKEN), eq(BUSINESS_ID), any(), eq(Set.of()), eq(true), eq(21), eq(0)))
			.thenReturn(List.of(sampleRow(null, "CREATE", "MEMBERSHIP")));

		AuditLogPageResponse page = service.listLogs(TOKEN, USER_ID, BUSINESS_ID, null);

		assertThat(page.items()).hasSize(1);
		assertThat(page.hasMore()).isFalse();
	}

	@Test
	void listLogsScopesBranchManagerToAllowedBranchesAndRejectsOtherBranch() {
		when(accountRepository.findActiveMemberships(TOKEN, USER_ID))
			.thenReturn(List.of(membership("BRANCH_MANAGER")));
		when(accountRepository.findBranches(TOKEN, BUSINESS_ID))
			.thenReturn(List.of(new BranchRow(BRANCH_1, BUSINESS_ID, "CN01", "Q1", null, null, "ACTIVE", null)));

		assertThatThrownBy(() -> service.listLogs(TOKEN, USER_ID, BUSINESS_ID,
				new AuditLogFilter(null, null, OTHER_BRANCH, null, null, null, null, 0, 20)))
			.isInstanceOf(ApiException.class)
			.satisfies(ex -> assertThat(((ApiException) ex).getStatus()).isEqualTo(HttpStatus.FORBIDDEN));

		when(auditLogRepository.findLogs(eq(TOKEN), eq(BUSINESS_ID), any(), eq(Set.of(BRANCH_1)), eq(false), eq(21),
				eq(0)))
			.thenReturn(List.of(sampleRow(BRANCH_1, "UPDATE", "BRANCH")));

		AuditLogPageResponse page = service.listLogs(TOKEN, USER_ID, BUSINESS_ID,
				new AuditLogFilter(null, null, BRANCH_1, null, null, null, null, 0, 20));
		assertThat(page.items()).hasSize(1);
	}

	@Test
	void exportExcelRejectsOver5000RowsWithoutRecordingExportLog() {
		when(accountRepository.findActiveMemberships(TOKEN, USER_ID))
			.thenReturn(List.of(membership("OWNER")));
		List<AuditLogRow> tooMany = new ArrayList<>(5001);
		for (int i = 0; i < 5001; i++) {
			tooMany.add(sampleRow(BRANCH_1, "CREATE", "BRANCH"));
		}
		when(auditLogRepository.findLogs(eq(TOKEN), eq(BUSINESS_ID), any(), any(), eq(true), eq(5001), eq(0)))
			.thenReturn(tooMany);

		assertThatThrownBy(() -> service.exportExcel(TOKEN, USER_ID, BUSINESS_ID, null))
			.isInstanceOf(ApiException.class)
			.satisfies(ex -> assertThat(((ApiException) ex).getCode()).isEqualTo("EXPORT_LIMIT_EXCEEDED"));

		verify(auditLogRepository, never()).insertLog(any());
	}

	@Test
	void exportExcelEscapesFormulasAndRecordsExportAction() throws Exception {
		when(accountRepository.findActiveMemberships(TOKEN, USER_ID))
			.thenReturn(List.of(membership("OWNER")));
		when(auditLogRepository.findLogs(eq(TOKEN), eq(BUSINESS_ID), any(), any(), eq(true), eq(5001), eq(0)))
			.thenReturn(List.of(new AuditLogRow(UUID.randomUUID(), BUSINESS_ID, USER_ID, "OWNER", "CREATE", "BRANCH",
					"=cmd|' /C calc'!A0", Map.of("secret", "hidden"), Map.of("name", "Q1"), BRANCH_1, "=1+1",
					OffsetDateTime.now(), new ActorUserRef("owner@example.com", "Owner"), new BranchNameRef("Q1"))));

		byte[] xlsx = service.exportExcel(TOKEN, USER_ID, BUSINESS_ID, null);

		try (XSSFWorkbook wb = new XSSFWorkbook(new ByteArrayInputStream(xlsx))) {
			assertThat(wb.getSheetAt(0).getRow(1).getCell(5).getStringCellValue()).startsWith("'");
			assertThat(wb.getSheetAt(0).getRow(1).getCell(7).getStringCellValue()).startsWith("'");
			assertThat(wb.getSheetAt(0).getRow(1).getCell(8).getStringCellValue()).contains("[REDACTED]");
		}
		verify(auditLogRepository).insertLog(any());
	}

	@Test
	@SuppressWarnings("unchecked")
	void exportExcelAcceptsMaxExportRowsFilterAndRecordForUserResolvesRole() throws Exception {
		when(accountRepository.findActiveMemberships(TOKEN, USER_ID))
			.thenReturn(List.of(membership("OWNER")));
		when(auditLogRepository.findLogs(eq(TOKEN), eq(BUSINESS_ID), any(), any(), eq(true), eq(5001), eq(0)))
			.thenReturn(List.of(sampleRow(BRANCH_1, "APPROVE", "VOUCHER")));

		AuditLogFilter exportFilter = new AuditLogFilter(null, null, null, null, null, null, null, 0,
				AuditLogService.MAX_EXPORT_ROWS);
		byte[] xlsx = service.exportExcel(TOKEN, USER_ID, BUSINESS_ID, exportFilter);
		assertThat(xlsx).isNotEmpty();

		service.recordForUser(TOKEN, BUSINESS_ID, USER_ID, "APPROVE", "VOUCHER", "v-1", BRANCH_1,
				Map.of("status", "ACTIVE"), Map.of("status", "USED"), "Đổi voucher");

		ArgumentCaptor<Map<String, Object>> captor = ArgumentCaptor.forClass(Map.class);
		verify(auditLogRepository, org.mockito.Mockito.times(2)).insertLog(captor.capture());
		assertThat(captor.getAllValues().get(1).get("actor_role")).isEqualTo("OWNER");
		assertThat(captor.getAllValues().get(1).get("object_type")).isEqualTo("VOUCHER");
	}

	private static MembershipRow membership(String roleName) {
		return new MembershipRow(UUID.randomUUID(), BUSINESS_ID, "ACTIVE", new RoleRef(roleName),
				new BusinessRow(BUSINESS_ID, "Brand", "Brand", "F&B", null, null, null));
	}

	private static AuditLogRow sampleRow(UUID branchId, String action, String objectType) {
		return new AuditLogRow(UUID.randomUUID(), BUSINESS_ID, USER_ID, "OWNER", action, objectType, "obj-1",
				Map.of("name", "Old"), Map.of("name", "New"), branchId, "Lý do", OffsetDateTime.now(),
				new ActorUserRef("owner@example.com", "Owner"), branchId == null ? null : new BranchNameRef("Q1"));
	}

}
