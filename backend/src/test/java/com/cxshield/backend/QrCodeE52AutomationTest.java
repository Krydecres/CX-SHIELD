package com.cxshield.backend;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.cxshield.backend.common.ApiException;
import com.cxshield.backend.dto.QrCodeResponseDto;
import com.cxshield.backend.service.QrCodeService;

/**
 * SCRUM-367: [E5.2] Kiểm thử tự động (qa-auto) mã QR theo bàn, khu vực, nhân viên, ca (Backend).
 * Story cha: SCRUM-135 | Task code: SCRUM-277.
 */
@SpringBootTest
@AutoConfigureMockMvc
class QrCodeE52AutomationTest {

	private static final UUID USER_ID = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");
	private static final UUID BRANCH_ID = UUID.fromString("11111111-1111-1111-1111-111111111111");
	private static final UUID QR_ID = UUID.fromString("22222222-2222-2222-2222-222222222222");

	@Autowired
	private MockMvc mockMvc;

	@MockitoBean
	private QrCodeService qrCodeService;

	private QrCodeResponseDto sample(String code, String type, String name, String status) {
		return new QrCodeResponseDto(
				QR_ID, BRANCH_ID, code, type, name, null, null, status,
				"https://app.cxshield.vn/s/" + code,
				Instant.parse("2026-12-09T08:00:00Z"), Instant.parse("2026-12-09T08:00:00Z"));
	}

	@Test
	@DisplayName("TC-01: Smoke tạo và lọc danh sách mã QR theo bàn/khu vực/nhân viên/ca")
	void smokeCreateAndListQrCodesByType() throws Exception {
		QrCodeResponseDto created = sample("CN01-B05", "TABLE", "Bàn 05", "ACTIVE");
		when(qrCodeService.createQrCode(any(), any())).thenReturn(created);
		when(qrCodeService.getQrCodes(any(), eq(BRANCH_ID), eq("TABLE"), eq("ACTIVE"), any()))
			.thenReturn(List.of(created));

		mockMvc.perform(post("/api/v1/qr-codes")
				.with(jwt().jwt(j -> j.subject(USER_ID.toString()).tokenValue("test-owner-jwt")))
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"branchId":"%s","type":"TABLE","name":"Bàn 05","code":"CN01-B05"}
						""".formatted(BRANCH_ID)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.data.code").value("CN01-B05"))
			.andExpect(jsonPath("$.data.type").value("TABLE"));

		mockMvc.perform(get("/api/v1/qr-codes")
				.param("branchId", BRANCH_ID.toString())
				.param("type", "TABLE")
				.param("status", "ACTIVE")
				.with(jwt().jwt(j -> j.subject(USER_ID.toString()).tokenValue("test-owner-jwt"))))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.data[0].code").value("CN01-B05"));
	}

	@Test
	@DisplayName("TC-02: Automation bật/tắt trạng thái, tái tạo mã QR và vô hiệu hóa (DELETE)")
	void automationToggleRegenerateAndDeleteQrCode() throws Exception {
		when(qrCodeService.updateStatus(any(), eq(QR_ID), eq("INACTIVE")))
			.thenReturn(sample("CN01-B05", "TABLE", "Bàn 05", "INACTIVE"));
		when(qrCodeService.regenerateQrCode(any(), eq(QR_ID)))
			.thenReturn(sample("CN01-B05-NEW", "TABLE", "Bàn 05", "ACTIVE"));
		when(qrCodeService.deleteQrCode(any(), eq(QR_ID)))
			.thenReturn(sample("CN01-B05-NEW", "TABLE", "Bàn 05", "INACTIVE"));

		mockMvc.perform(patch("/api/v1/qr-codes/{id}/status", QR_ID)
				.with(jwt().jwt(j -> j.subject(USER_ID.toString()).tokenValue("test-owner-jwt")))
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"status":"INACTIVE"}
						"""))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.data.status").value("INACTIVE"));

		mockMvc.perform(post("/api/v1/qr-codes/{id}/regenerate", QR_ID)
				.with(jwt().jwt(j -> j.subject(USER_ID.toString()).tokenValue("test-owner-jwt"))))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.data.code").value("CN01-B05-NEW"));

		mockMvc.perform(delete("/api/v1/qr-codes/{id}", QR_ID)
				.with(jwt().jwt(j -> j.subject(USER_ID.toString()).tokenValue("test-owner-jwt"))))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.data.status").value("INACTIVE"));
	}

	@Test
	@DisplayName("TC-03: Automation chặn mã trùng (409) và truy cập không JWT (401)")
	void automationRejectsDuplicateCodeAndUnauthenticated() throws Exception {
		mockMvc.perform(get("/api/v1/qr-codes"))
			.andExpect(status().isUnauthorized());

		when(qrCodeService.createQrCode(any(), any()))
			.thenThrow(new ApiException(HttpStatus.CONFLICT, "QR_CODE_DUPLICATE", "Mã QR đã tồn tại"));

		mockMvc.perform(post("/api/v1/qr-codes")
				.with(jwt().jwt(j -> j.subject(USER_ID.toString()).tokenValue("test-owner-jwt")))
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"branchId":"%s","type":"TABLE","name":"Bàn 05","code":"CN01-B05"}
						""".formatted(BRANCH_ID)))
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value("QR_CODE_DUPLICATE"));
	}

}
