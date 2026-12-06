package com.cxshield.backend.controller;

import com.cxshield.backend.common.ApiResponse;
import com.cxshield.backend.dto.QrCodeRequestDto;
import com.cxshield.backend.dto.QrCodeResponseDto;
import com.cxshield.backend.repository.QrCodeRepository;
import com.cxshield.backend.service.QrCodeService;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/qr-codes")
public class QrCodeController {

    private final QrCodeService qrCodeService;

    @Autowired
    public QrCodeController(QrCodeService qrCodeService) {
        this.qrCodeService = qrCodeService;
    }

    public QrCodeController(QrCodeRepository qrCodeRepository) {
        this.qrCodeService = new QrCodeService(qrCodeRepository, false);
    }

    @GetMapping
    public ApiResponse<List<QrCodeResponseDto>> getQrCodes(
            @AuthenticationPrincipal Jwt jwt,
            @RequestParam(required = false) UUID branchId,
            @RequestParam(required = false) String type,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String keyword) {
        return ApiResponse.success("Lấy danh sách mã QR thành công",
                qrCodeService.getQrCodes(jwt, branchId, type, status, keyword));
    }

    public ApiResponse<List<QrCodeResponseDto>> getQrCodes(UUID branchId) {
        return getQrCodes(null, branchId, null, null, null);
    }

    @GetMapping("/{id}")
    public ApiResponse<QrCodeResponseDto> getQrCodeById(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id) {
        return ApiResponse.success(qrCodeService.getQrCodeById(jwt, id));
    }

    public ApiResponse<QrCodeResponseDto> getQrCodeById(UUID id) {
        return getQrCodeById(null, id);
    }

    @PostMapping
    public ApiResponse<QrCodeResponseDto> createQrCode(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody QrCodeRequestDto request) {
        return ApiResponse.success("Tạo mã QR thành công", qrCodeService.createQrCode(jwt, request));
    }

    public ApiResponse<QrCodeResponseDto> createQrCode(QrCodeRequestDto request) {
        return createQrCode(null, request);
    }

    @PutMapping("/{id}")
    public ApiResponse<QrCodeResponseDto> updateQrCode(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id,
            @RequestBody QrCodeRequestDto request) {
        return ApiResponse.success("Cập nhật mã QR thành công", qrCodeService.updateQrCode(jwt, id, request));
    }

    @RequestMapping(value = "/{id}/status", method = {RequestMethod.PATCH, RequestMethod.PUT})
    public ApiResponse<QrCodeResponseDto> updateQrCodeStatus(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id,
            @RequestBody Map<String, String> body) {
        String status = body != null ? body.get("status") : null;
        return ApiResponse.success("Cập nhật trạng thái mã QR thành công", qrCodeService.updateStatus(jwt, id, status));
    }

    @PostMapping("/{id}/regenerate")
    public ApiResponse<QrCodeResponseDto> regenerateQrCode(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id) {
        return ApiResponse.success("Tái tạo mã QR thành công", qrCodeService.regenerateQrCode(jwt, id));
    }

    @DeleteMapping("/{id}")
    public ApiResponse<QrCodeResponseDto> deleteQrCode(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id) {
        return ApiResponse.success("Đã vô hiệu hóa mã QR", qrCodeService.deleteQrCode(jwt, id));
    }

    @PostMapping("/ensure-default")
    public ApiResponse<QrCodeResponseDto> ensureDefaultQrCode(
            @AuthenticationPrincipal Jwt jwt,
            @RequestParam UUID branchId) {
        boolean hadExisting = !qrCodeService.getQrCodes(jwt, branchId, null, null, null).isEmpty();
        QrCodeResponseDto dto = qrCodeService.ensureDefaultQrCode(jwt, branchId);
        String msg = hadExisting ? "Chi nhánh đã có mã QR" : "Đã khởi tạo mã QR mặc định cho chi nhánh";
        return ApiResponse.success(msg, dto);
    }

    public ApiResponse<QrCodeResponseDto> ensureDefaultQrCode(UUID branchId) {
        return ensureDefaultQrCode(null, branchId);
    }

    public static String defaultCodeForBranch(UUID branchId) {
        return QrCodeService.defaultCodeForBranch(branchId);
    }
}
