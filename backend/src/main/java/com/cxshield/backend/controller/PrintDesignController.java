package com.cxshield.backend.controller;

import com.cxshield.backend.common.ApiException;
import com.cxshield.backend.common.ApiResponse;
import com.cxshield.backend.dto.PrintDesignRequestDto;
import com.cxshield.backend.dto.PrintDesignResponseDto;
import com.cxshield.backend.entity.PrintDesign;
import com.cxshield.backend.entity.QrCode;
import com.cxshield.backend.repository.PrintDesignRepository;
import com.cxshield.backend.repository.QrCodeRepository;
import com.cxshield.backend.service.PrintExportService;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.io.IOException;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/print-designs")
public class PrintDesignController {

    private final PrintDesignRepository printDesignRepository;
    private final QrCodeRepository qrCodeRepository;
    private final PrintExportService printExportService;

    /** Địa chỉ web khảo sát in vào mã QR; test dựng controller trực tiếp dùng giá trị mặc định. */
    @org.springframework.beans.factory.annotation.Value("${cxshield.frontend.url:https://cxshield.vn}")
    private String surveyBaseUrl = "https://cxshield.vn";

    private com.cxshield.backend.common.CurrentMemberGuard memberGuard;

    /** Không bắt buộc để test đơn vị dựng controller không cần. */
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    void setMemberGuard(com.cxshield.backend.common.CurrentMemberGuard memberGuard) {
        this.memberGuard = memberGuard;
    }

    private void requireMember(UUID businessId) {
        if (memberGuard != null) {
            memberGuard.requireMember(businessId);
        }
    }


    public PrintDesignController(PrintDesignRepository printDesignRepository,
                                 QrCodeRepository qrCodeRepository,
                                 PrintExportService printExportService) {
        this.printDesignRepository = printDesignRepository;
        this.qrCodeRepository = qrCodeRepository;
        this.printExportService = printExportService;
    }

    /**
     * E5.3: Lấy danh sách thiết kế ấn phẩm in ấn
     */
    @GetMapping
    public ApiResponse<List<PrintDesignResponseDto>> getDesigns(
            @RequestParam(required = false) UUID businessId) {
        requireMember(businessId);
        List<PrintDesign> list = printDesignRepository.findByBusinessId(businessId);
        List<PrintDesignResponseDto> dtos = list.stream().map(this::toDto).toList();
        return ApiResponse.success("Lấy danh sách thiết kế thành công", dtos);
    }

    /**
     * E5.3: Lấy chi tiết một thiết kế ấn phẩm
     */
    @GetMapping("/{id}")
    public ApiResponse<PrintDesignResponseDto> getDesignById(@PathVariable UUID id) {
        PrintDesign design = printDesignRepository.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "DESIGN_NOT_FOUND", "Không tìm thấy mẫu thiết kế"));
        requireMember(design.getBusinessId());
        return ApiResponse.success(toDto(design));
    }

    /**
     * E5.3: Tạo hoặc cập nhật thiết kế ấn phẩm in ấn
     */
    @PostMapping
    public ApiResponse<PrintDesignResponseDto> createOrUpdateDesign(
            @Valid @RequestBody PrintDesignRequestDto request) {
        if (request.qrCodeId() == null) {
            throw new IllegalArgumentException("Mã QR liên kết không được để trống");
        }
        if (request.brandName() == null || request.brandName().isBlank()) {
            throw new IllegalArgumentException("Tên thương hiệu không được để trống");
        }

        QrCode qrCode = qrCodeRepository.findById(request.qrCodeId())
                .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "QR_NOT_FOUND", "Mã QR liên kết không tồn tại"));

        String template = "TABLE_TENT_A6";
        if (request.template() != null) {
            String t = request.template().toUpperCase();
            // Map old enum values to new schema values
            template = switch (t) {
                case "TABLE_TENT", "TABLE_TENT_A6" -> "TABLE_TENT_A6";
                case "COUNTER_STAND", "COUNTER_STAND_A5" -> "COUNTER_STAND_A5";
                case "WINDOW_STICKER" -> "WINDOW_STICKER";
                case "CARD_NFC" -> "CARD_NFC";
                default -> t;
            };
        }

        UUID businessId = request.businessId() != null
                ? request.businessId()
                : UUID.fromString("a0eebc99-9c0b-4ef8-bb6d-6bb9bd380a11");

        requireMember(businessId);
        if (memberGuard != null && request.id() != null) {
            printDesignRepository.findById(request.id()).ifPresent(old -> requireMember(old.getBusinessId()));
        }

        UUID designId = request.id() != null ? request.id() : UUID.randomUUID();

        PrintDesign design = new PrintDesign(
                designId,
                businessId,
                qrCode.getId(),
                template,
                request.brandName().trim(),
                request.ctaText() != null ? request.ctaText().trim() : "Quét mã để đánh giá & nhận ưu đãi",
                request.color() != null ? request.color().trim() : "#1E3A8A",
                request.logoUrl(),
                request.exportFormat() != null ? request.exportFormat().toUpperCase() : "PDF",
                request.size() != null ? request.size().toUpperCase() : "A6",
                null
        );

        PrintDesign saved = printDesignRepository.save(design);
        return ApiResponse.success("Lưu thiết kế ấn phẩm thành công", toDto(saved));
    }

    /**
     * E5.1: Xóa mẫu thiết kế ấn phẩm
     */
    @DeleteMapping("/{id}")
    public ApiResponse<Void> deleteDesign(@PathVariable UUID id) {
        if (memberGuard != null) {
            printDesignRepository.findById(id).ifPresent(old -> requireMember(old.getBusinessId()));
        }
        boolean deleted = printDesignRepository.deleteById(id);
        if (!deleted) {
            throw new ApiException(HttpStatus.NOT_FOUND, "DESIGN_NOT_FOUND", "Không tìm thấy mẫu thiết kế để xóa");
        }
        return ApiResponse.success("Xóa mẫu thiết kế thành công", null);
    }

    /**
     * E5.3: Xuất file in ấn vector chuẩn PDF/PNG độ phân giải cao (≥ 300 dpi)
     */
    @GetMapping("/{id}/export")
    public ResponseEntity<byte[]> exportPrintDesign(
            @PathVariable UUID id,
            @RequestParam(defaultValue = "pdf") String format,
            @RequestParam(defaultValue = "300") int dpi) throws IOException {

        PrintDesign design = printDesignRepository.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "DESIGN_NOT_FOUND", "Không tìm thấy mẫu thiết kế"));
        requireMember(design.getBusinessId());

        QrCode qrCode = qrCodeRepository.findById(design.getQrCodeId()).orElse(null);
        String qrValue = qrCode != null ? qrCode.getCode() : "MC-B04";
        String targetUrl = surveyBaseUrl + "/survey?qr=" + qrValue;

        int finalDpi = Math.max(dpi, 300); // Đảm bảo tối thiểu 300 DPI theo tiêu chí nghiệm thu

        byte[] fileBytes;
        MediaType contentType;
        String extension;

        if ("png".equalsIgnoreCase(format)) {
            fileBytes = printExportService.exportToPngBytes(design, qrCode, targetUrl, finalDpi);
            contentType = MediaType.IMAGE_PNG;
            extension = "png";
        } else {
            fileBytes = printExportService.exportToPdfBytes(design, qrCode, targetUrl, finalDpi);
            contentType = MediaType.APPLICATION_PDF;
            extension = "pdf";
        }

        String filename = String.format("an-pham-qr-%s-%sdpi.%s",
                design.getSize().toLowerCase(), finalDpi, extension);

        return ResponseEntity.ok()
                .contentType(contentType)
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + filename + "\"")
                .header("X-Print-DPI", String.valueOf(finalDpi))
                .body(fileBytes);
    }

    private PrintDesignResponseDto toDto(PrintDesign design) {
        QrCode qrCode = qrCodeRepository.findById(design.getQrCodeId()).orElse(null);
        String code = qrCode != null ? qrCode.getCode() : "MC-B04";
        String targetUrl = surveyBaseUrl + "/survey?qr=" + code;
        String downloadUrl = "/api/v1/print-designs/" + design.getId() + "/export?format="
                + design.getExportFormat().toLowerCase() + "&dpi=300";

        return new PrintDesignResponseDto(
                design.getId(),
                design.getBusinessId(),
                design.getQrCodeId(),
                code,
                targetUrl,
                design.getTemplate(),
                getTemplateDisplayName(design.getTemplate()),
                design.getBrandName(),
                design.getCtaText(),
                design.getColor(),
                design.getLogoUrl(),
                design.getExportFormat(),
                design.getSize(),
                downloadUrl,
                design.getCreatedAt()
        );
    }

    private String getTemplateDisplayName(String template) {
        return switch (template) {
            case "TABLE_TENT_A6" -> "Biển để bàn tam giác (A6)";
            case "COUNTER_STAND_A5" -> "Đế mica quầy thu ngân (A5)";
            case "WINDOW_STICKER" -> "Decal dán cửa kính / quầy";
            case "CARD_NFC" -> "Thẻ chạm NFC để bàn";
            default -> template;
        };
    }
}