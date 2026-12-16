package com.cxshield.backend.controller;

import com.cxshield.backend.audit.AuditLogService;
import com.cxshield.backend.common.ApiResponse;
import com.cxshield.backend.dto.*;
import com.cxshield.backend.service.FunnelSettingsService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1")
public class FunnelSettingsController {

    private final FunnelSettingsService funnelSettingsService;
    private final AuditLogService auditLogService;

    public FunnelSettingsController(FunnelSettingsService funnelSettingsService) {
        this(funnelSettingsService, null);
    }

    @Autowired
    public FunnelSettingsController(FunnelSettingsService funnelSettingsService,
            @Autowired(required = false) AuditLogService auditLogService) {
        this.funnelSettingsService = funnelSettingsService;
        this.auditLogService = auditLogService;
    }

    // 1. Quản lý Từ khóa gợi ý SEO (Review Keywords)
    @GetMapping("/businesses/{businessId}/keywords")
    public ResponseEntity<ApiResponse<List<ReviewKeywordDto>>> getKeywords(
            @PathVariable UUID businessId,
            @RequestParam(required = false) String industry
    ) {
        List<ReviewKeywordDto> keywords = funnelSettingsService.getKeywords(businessId, industry);
        return ResponseEntity.ok(ApiResponse.success(keywords));
    }

    @PostMapping("/businesses/{businessId}/keywords")
    public ResponseEntity<ApiResponse<ReviewKeywordDto>> addKeyword(
            @PathVariable UUID businessId,
            @RequestBody CreateKeywordRequestDto request
    ) {
        ReviewKeywordDto created = funnelSettingsService.addKeyword(businessId, request);
        recordAudit(businessId, "CREATE", "FUNNEL_KEYWORD",
                created.id() != null ? created.id().toString() : null,
                null, Map.of("keyword", created.keyword(), "industry", created.industry()),
                "Thêm từ khóa gợi ý đánh giá");
        return ResponseEntity.ok(ApiResponse.success("Thêm từ khóa gợi ý thành công", created));
    }

    @PutMapping("/businesses/{businessId}/keywords/{keywordId}")
    public ResponseEntity<ApiResponse<ReviewKeywordDto>> updateKeyword(
            @PathVariable UUID businessId,
            @PathVariable UUID keywordId,
            @RequestBody UpdateKeywordRequestDto request
    ) {
        ReviewKeywordDto updated = funnelSettingsService.updateKeyword(businessId, keywordId, request);
        recordAudit(businessId, "UPDATE", "FUNNEL_KEYWORD", keywordId.toString(),
                null, Map.of("keyword", updated.keyword(), "active", updated.active()),
                "Cập nhật từ khóa gợi ý đánh giá");
        return ResponseEntity.ok(ApiResponse.success("Cập nhật từ khóa thành công", updated));
    }

    @DeleteMapping("/businesses/{businessId}/keywords/{keywordId}")
    public ResponseEntity<ApiResponse<Void>> deleteKeyword(
            @PathVariable UUID businessId,
            @PathVariable UUID keywordId
    ) {
        funnelSettingsService.deleteKeyword(businessId, keywordId);
        recordAudit(businessId, "DELETE", "FUNNEL_KEYWORD", keywordId.toString(),
                Map.of("keywordId", keywordId.toString()), null, "Xóa từ khóa gợi ý đánh giá");
        return ResponseEntity.ok(ApiResponse.success("Xóa từ khóa thành công", null));
    }

    @PostMapping("/businesses/{businessId}/keywords/apply-template")
    public ResponseEntity<ApiResponse<List<ReviewKeywordDto>>> applyTemplate(
            @PathVariable UUID businessId,
            @RequestParam(defaultValue = "F&B") String industry
    ) {
        List<ReviewKeywordDto> keywords = funnelSettingsService.applyIndustryTemplate(businessId, industry);
        recordAudit(businessId, "UPDATE", "FUNNEL_KEYWORD", businessId.toString(),
                null, Map.of("industry", industry, "count", keywords.size()),
                "Áp dụng bộ từ khóa mẫu theo ngành");
        return ResponseEntity.ok(ApiResponse.success("Áp dụng bộ từ khóa mẫu ngành " + industry + " thành công", keywords));
    }

    // 2. Quản lý Quy tắc Phân luồng Cảm xúc (Routing Rules)
    @GetMapping("/businesses/{businessId}/routing-rules")
    public ResponseEntity<ApiResponse<RoutingRuleDto>> getRoutingRule(@PathVariable UUID businessId) {
        RoutingRuleDto rule = funnelSettingsService.getRoutingRule(businessId);
        return ResponseEntity.ok(ApiResponse.success(rule));
    }

    @PutMapping("/businesses/{businessId}/routing-rules")
    public ResponseEntity<ApiResponse<RoutingRuleDto>> updateRoutingRule(
            @PathVariable UUID businessId,
            @RequestBody UpdateRoutingRuleRequestDto request
    ) {
        RoutingRuleDto updated = funnelSettingsService.updateRoutingRule(businessId, request);
        recordAudit(businessId, "UPDATE", "FUNNEL_ROUTING_RULE", businessId.toString(),
                null, Map.of("satisfiedMinScore", updated.satisfiedMinScore(),
                        "satisfiedMaxScore", updated.satisfiedMaxScore(),
                        "publicReviewEnabled", updated.publicReviewEnabled()),
                "Cập nhật cấu hình phân luồng cảm xúc");
        return ResponseEntity.ok(ApiResponse.success("Cập nhật quy tắc phân luồng cảm xúc thành công", updated));
    }

    // 3. Danh mục Template từ khóa gợi ý theo ngành
    @GetMapping("/funnel-settings/industry-templates")
    public ResponseEntity<ApiResponse<List<IndustryTemplateDto>>> getIndustryTemplates() {
        List<IndustryTemplateDto> templates = funnelSettingsService.getIndustryTemplates();
        return ResponseEntity.ok(ApiResponse.success(templates));
    }

    private void recordAudit(UUID businessId, String action, String objectType, String objectId,
            Map<String, Object> beforeData, Map<String, Object> afterData, String reason) {
        if (auditLogService == null) {
            return;
        }
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof Jwt jwt && jwt.getSubject() != null) {
            auditLogService.recordForUser(jwt.getTokenValue(), businessId, UUID.fromString(jwt.getSubject()),
                    action, objectType, objectId, null, beforeData, afterData, reason);
        }
    }
}

