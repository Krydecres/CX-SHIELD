package com.cxshield.backend;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.cxshield.backend.account.AccountRepository;
import com.cxshield.backend.account.AccountRepository.BusinessRow;
import com.cxshield.backend.account.AccountRepository.MembershipRow;
import com.cxshield.backend.account.AccountRepository.RoleRef;
import com.cxshield.backend.dto.QrCodeResponseDto;
import com.cxshield.backend.entity.QrCode;
import com.cxshield.backend.repository.QrCodeRepository;
import com.cxshield.backend.service.QrCodeService;

/**
 * SCRUM-365: [E5.2] Kiểm thử mã nguồn mã QR theo bàn, khu vực, nhân viên, ca (qa-wb).
 * Story cha: SCRUM-135 | Task code: SCRUM-277.
 */
@SpringBootTest
@AutoConfigureMockMvc
class QrCodeE52SourceTest {

	@Autowired
	private MockMvc mockMvc;

	@MockitoBean
	private QrCodeService qrCodeService;

	@Test
	@DisplayName("TC-01: Chặn GET/POST/DELETE /api/v1/qr-codes khi không có JWT (HTTP 401)")
	void rejectsUnauthenticatedQrManagementRequests() throws Exception {
		UUID id = UUID.randomUUID();
		mockMvc.perform(get("/api/v1/qr-codes"))
			.andExpect(status().isUnauthorized());
		mockMvc.perform(post("/api/v1/qr-codes")
				.contentType(MediaType.APPLICATION_JSON)
				.content("{}"))
			.andExpect(status().isUnauthorized());
		mockMvc.perform(delete("/api/v1/qr-codes/{id}", id))
			.andExpect(status().isUnauthorized());

		verify(qrCodeService, never()).getQrCodes(any(), any(), any(), any(), any());
	}

	@Test
	@DisplayName("TC-02: Tái hiện lỗi rò rỉ dữ liệu liên cơ sở khi gọi getQrCodes với branchId=null")
	void detectsCrossTenantLeakWhenBranchIdIsNull() {
		UUID userId = UUID.randomUUID();
		UUID ownBusinessId = UUID.randomUUID();
		UUID ownBranchId = UUID.randomUUID();
		UUID otherTenantBranchId = UUID.randomUUID();

		QrCodeRepository qrRepo = mock(QrCodeRepository.class);
		AccountRepository accountRepo = mock(AccountRepository.class);

		MembershipRow ownerOfA = new MembershipRow(
				UUID.randomUUID(), ownBusinessId, "ACTIVE",
				new RoleRef("OWNER"),
				new BusinessRow(ownBusinessId, "Business A", "Business A", "F&B", "0901", null, "#1E40AF"));
		when(accountRepo.findActiveMemberships("owner-a-jwt", userId)).thenReturn(List.of(ownerOfA));

		QrCode qrA = new QrCode(UUID.randomUUID(), ownBranchId, "A-B01", "TABLE", "Bàn 01", "ACTIVE");
		QrCode qrOtherTenant = new QrCode(UUID.randomUUID(), otherTenantBranchId, "B-B99", "TABLE", "Bàn 99 (Tenant B)", "ACTIVE");
		when(qrRepo.findByBranchIdAndType(eq(null), eq(null))).thenReturn(List.of(qrA, qrOtherTenant));

		Jwt jwt = Jwt.withTokenValue("owner-a-jwt")
			.header("alg", "none")
			.subject(userId.toString())
			.build();

		QrCodeService realService = new QrCodeService(qrRepo, null, accountRepo, null, true);
		List<QrCodeResponseDto> result = realService.getQrCodes(jwt, null, null, null, null);

		// Da fix SCRUM-556: getQrCodes(branchId=null) co lap theo co so cua OWNER, khong tra ve ma QR cua tenant B
		assertThat(result).extracting(QrCodeResponseDto::code).doesNotContain("B-B99");
	}

}
