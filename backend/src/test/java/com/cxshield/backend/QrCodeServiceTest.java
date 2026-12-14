package com.cxshield.backend;

import com.cxshield.backend.account.AccountRepository;
import com.cxshield.backend.account.AccountRepository.BranchRow;
import com.cxshield.backend.account.AccountRepository.BusinessRow;
import com.cxshield.backend.account.AccountRepository.MembershipRow;
import com.cxshield.backend.account.AccountRepository.RoleRef;
import com.cxshield.backend.common.ApiException;
import com.cxshield.backend.db.Db;
import com.cxshield.backend.dto.QrCodeRequestDto;
import com.cxshield.backend.dto.QrCodeResponseDto;
import com.cxshield.backend.entity.QrCode;
import com.cxshield.backend.repository.QrCodeRepository;
import com.cxshield.backend.service.QrCodeService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.jwt.Jwt;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class QrCodeServiceTest {

    private QrCodeRepository repository;
    private QrCodeService service;
    private final UUID branchId = UUID.fromString("b0eebc99-9c0b-4ef8-bb6d-6bb9bd380a22");

    @BeforeEach
    void setUp() {
        repository = new QrCodeRepository();
        service = new QrCodeService(repository);
    }

    @Test
    @DisplayName("E5.2: Tạo đủ 5 loại QR (TABLE, AREA, STAFF, SHIFT, DEPARTMENT)")
    void testCreateAllFiveQrTypes() {
        QrCodeResponseDto table = service.createQrCode(null, new QrCodeRequestDto(branchId, "MC-T01", "TABLE", "Bàn 01"));
        QrCodeResponseDto area = service.createQrCode(null, new QrCodeRequestDto(branchId, "MC-A01", "AREA", "Khu VIP"));
        QrCodeResponseDto dept = service.createQrCode(null, new QrCodeRequestDto(branchId, "MC-D01", "DEPARTMENT", "Bếp"));
        QrCodeResponseDto staff = service.createQrCode(null, new QrCodeRequestDto(
                branchId, "MC-S01", "STAFF", "Nguyễn Văn A", null, UUID.randomUUID(), "ACTIVE"));
        QrCodeResponseDto shift = service.createQrCode(null, new QrCodeRequestDto(
                branchId, "MC-SH01", "SHIFT", "Ca sáng", UUID.randomUUID(), null, "ACTIVE"));

        assertEquals("TABLE", table.type());
        assertEquals("AREA", area.type());
        assertEquals("DEPARTMENT", dept.type());
        assertEquals("STAFF", staff.type());
        assertEquals("SHIFT", shift.type());
        assertNotNull(staff.membershipId());
        assertNotNull(shift.shiftId());
    }

    @Test
    @DisplayName("E5.2: Chặn tạo 2 QR ACTIVE cho cùng 1 đối tượng (case/whitespace normalized)")
    void testDuplicateActiveTargetThrowsConflict() {
        service.createQrCode(null, new QrCodeRequestDto(branchId, "MC-T01", "TABLE", "Bàn 01"));

        ApiException ex = assertThrows(ApiException.class, () ->
                service.createQrCode(null, new QrCodeRequestDto(branchId, "MC-T02", "TABLE", "  bàn   01 ")));
        assertEquals(HttpStatus.CONFLICT, ex.getStatus());
        assertEquals("QR_TARGET_ALREADY_ACTIVE", ex.getCode());
    }

    @Test
    @DisplayName("E5.2: Chặn tạo mã QR trùng code trong cùng branch")
    void testDuplicateCodeThrowsConflict() {
        ApiException ex = assertThrows(ApiException.class, () ->
                service.createQrCode(null, new QrCodeRequestDto(branchId, "MC-B04", "AREA", "Khu A")));
        assertEquals(HttpStatus.CONFLICT, ex.getStatus());
        assertEquals("QR_CODE_DUPLICATE", ex.getCode());
    }

    @Test
    @DisplayName("E5.2: Validation theo loại QR - thiếu membershipId, shiftId, hoặc gắn sai loại")
    void testValidationByType() {
        ApiException missingStaff = assertThrows(ApiException.class, () ->
                service.createQrCode(null, new QrCodeRequestDto(branchId, null, "STAFF", "NV A", null, null, null)));
        assertEquals("MISSING_MEMBERSHIP", missingStaff.getCode());

        ApiException missingShift = assertThrows(ApiException.class, () ->
                service.createQrCode(null, new QrCodeRequestDto(branchId, null, "SHIFT", "Ca sáng", null, null, null)));
        assertEquals("MISSING_SHIFT", missingShift.getCode());

        ApiException invalidCombo = assertThrows(ApiException.class, () ->
                service.createQrCode(null, new QrCodeRequestDto(branchId, null, "TABLE", "Bàn 02", UUID.randomUUID(), null, null)));
        assertEquals("INVALID_TARGET_COMBINATION", invalidCombo.getCode());
    }

    @Test
    @DisplayName("E5.2: Update, bật/tắt status và soft delete QR")
    void testUpdateStatusAndSoftDelete() {
        QrCodeResponseDto created = service.createQrCode(null, new QrCodeRequestDto(branchId, "MC-A02", "AREA", "Sân vườn"));
        QrCodeResponseDto updated = service.updateQrCode(null, created.id(),
                new QrCodeRequestDto(branchId, null, "AREA", "Sân vườn VIP"));
        assertEquals("Sân vườn VIP", updated.name());

        QrCodeResponseDto deactivated = service.updateStatus(null, created.id(), "INACTIVE");
        assertEquals("INACTIVE", deactivated.status());
        assertTrue(repository.findByCode("MC-A02").isEmpty(), "QR INACTIVE không được dùng khi quét");

        // Có thể tạo QR mới cho cùng đối tượng khi QR cũ đã INACTIVE
        QrCodeResponseDto recreated = service.createQrCode(null, new QrCodeRequestDto(branchId, "MC-A03", "AREA", "Sân vườn VIP"));
        assertEquals("ACTIVE", recreated.status());

        QrCodeResponseDto deleted = service.deleteQrCode(null, recreated.id());
        assertEquals("INACTIVE", deleted.status());
    }

    @Test
    @DisplayName("E5.2: Regenerate tạo code mới và chuyển QR cũ sang INACTIVE")
    void testRegenerateQrCode() {
        QrCodeResponseDto oldQr = service.createQrCode(null, new QrCodeRequestDto(branchId, "MC-BP01", "DEPARTMENT", "Bar"));
        QrCodeResponseDto newQr = service.regenerateQrCode(null, oldQr.id());

        assertNotEquals(oldQr.id(), newQr.id());
        assertNotEquals(oldQr.code(), newQr.code());
        assertEquals("ACTIVE", newQr.status());
        assertEquals("INACTIVE", service.getQrCodeById(null, oldQr.id()).status());

        List<QrCodeResponseDto> activeBars = service.getQrCodes(null, branchId, "DEPARTMENT", "ACTIVE", "Bar");
        assertEquals(1, activeBars.size());
        assertEquals(newQr.id(), activeBars.getFirst().id());
    }

    @Test
    @DisplayName("E5.2: Không truyền branchId chỉ trả về QR thuộc chi nhánh của chính cơ sở, không rò rỉ cross-tenant")
    void testGetQrCodesWithoutBranchIdIsTenantScoped() {
        UUID userId = UUID.randomUUID();
        UUID ownBusinessId = UUID.randomUUID();
        UUID ownBranchId = UUID.randomUUID();
        UUID otherBranchId = UUID.randomUUID();

        QrCodeRepository qrRepo = mock(QrCodeRepository.class);
        AccountRepository accountRepo = mock(AccountRepository.class);

        MembershipRow owner = new MembershipRow(
                UUID.randomUUID(), ownBusinessId, "ACTIVE",
                new RoleRef("OWNER"),
                new BusinessRow(ownBusinessId, "Own Biz", "Own Biz", "F&B", "0901", null, "#1E40AF"));
        when(accountRepo.findActiveMemberships("owner-jwt", userId)).thenReturn(List.of(owner));
        when(accountRepo.findBranches("owner-jwt", ownBusinessId)).thenReturn(List.of(
                new BranchRow(ownBranchId, ownBusinessId, "CN-01", "Chi nhánh 01", null, null, "ACTIVE", null)));

        QrCode ownQr = new QrCode(UUID.randomUUID(), ownBranchId, "A-B01", "TABLE", "Bàn 01", "ACTIVE");
        when(qrRepo.findByBranchIdAndType(ownBranchId, null)).thenReturn(List.of(ownQr));
        when(qrRepo.findByBranchIdAndType(otherBranchId, null))
                .thenReturn(List.of(new QrCode(UUID.randomUUID(), otherBranchId, "B-B99", "TABLE", "Bàn 99", "ACTIVE")));

        Jwt jwt = Jwt.withTokenValue("owner-jwt").header("alg", "none").subject(userId.toString()).build();
        QrCodeService scopedService = new QrCodeService(qrRepo, null, accountRepo, null, true);

        List<QrCodeResponseDto> result = scopedService.getQrCodes(jwt, null, null, null, null);

        assertEquals(1, result.size());
        assertEquals("A-B01", result.getFirst().code());
        verify(qrRepo, never()).findByBranchIdAndType(null, null);
    }

    @Test
    @DisplayName("E5.2: BRANCH_MANAGER không truyền branchId chỉ thấy QR của chi nhánh được phân công")
    void testGetQrCodesWithoutBranchIdForBranchManagerFiltersAssignedBranches() {
        UUID userId = UUID.randomUUID();
        UUID membershipId = UUID.randomUUID();
        UUID businessId = UUID.randomUUID();
        UUID assignedBranchId = UUID.randomUUID();
        UUID unassignedBranchId = UUID.randomUUID();

        QrCodeRepository qrRepo = mock(QrCodeRepository.class);
        AccountRepository accountRepo = mock(AccountRepository.class);
        Db db = mock(Db.class);

        MembershipRow bm = new MembershipRow(
                membershipId, businessId, "ACTIVE",
                new RoleRef("BRANCH_MANAGER"),
                new BusinessRow(businessId, "Biz", "Biz", "F&B", "0901", null, "#1E40AF"));
        when(accountRepo.findActiveMemberships("bm-jwt", userId)).thenReturn(List.of(bm));
        when(accountRepo.findBranches("bm-jwt", businessId)).thenReturn(List.of(
                new BranchRow(assignedBranchId, businessId, "CN-01", "CN 01", null, null, "ACTIVE", null),
                new BranchRow(unassignedBranchId, businessId, "CN-02", "CN 02", null, null, "ACTIVE", null)));
        when(db.service()).thenReturn(Db.Session.SERVICE);
        when(db.list(Db.Session.SERVICE, Map.class,
                "select branch_id from branch_access where membership_id = ?", membershipId))
                .thenReturn(List.of(Map.of("branch_id", assignedBranchId.toString())));

        QrCode assignedQr = new QrCode(UUID.randomUUID(), assignedBranchId, "BM-01", "TABLE", "Bàn 01", "ACTIVE");
        when(qrRepo.findByBranchIdAndType(assignedBranchId, null)).thenReturn(List.of(assignedQr));

        Jwt jwt = Jwt.withTokenValue("bm-jwt").header("alg", "none").subject(userId.toString()).build();
        QrCodeService scopedService = new QrCodeService(qrRepo, null, accountRepo, db, true);

        List<QrCodeResponseDto> result = scopedService.getQrCodes(jwt, null, null, null, null);

        assertEquals(1, result.size());
        assertEquals("BM-01", result.getFirst().code());
        verify(qrRepo, never()).findByBranchIdAndType(unassignedBranchId, null);
    }
}
