package com.cxshield.backend.dto;

import java.util.UUID;

/**
 * SCRUM-551: DTO công khai cho endpoint lấy phiên khảo sát.
 * Chỉ chứa trường khách hàng cần hiển thị — tuyệt đối không lộ client_ip,
 * user_agent, recaptcha_score, customer_id hay pos_transaction_id của entity.
 */
public class SurveySessionPublicDto {
    private UUID sessionId;
    private UUID businessId;
    private UUID branchId;
    private String businessName;
    private String branchName;
    private String status;
    private String tableOrAreaCode;

    public SurveySessionPublicDto() {}

    public SurveySessionPublicDto(
            UUID sessionId,
            UUID businessId,
            UUID branchId,
            String businessName,
            String branchName,
            String status,
            String tableOrAreaCode) {
        this.sessionId = sessionId;
        this.businessId = businessId;
        this.branchId = branchId;
        this.businessName = businessName;
        this.branchName = branchName;
        this.status = status;
        this.tableOrAreaCode = tableOrAreaCode;
    }

    public UUID getSessionId() { return sessionId; }
    public void setSessionId(UUID sessionId) { this.sessionId = sessionId; }
    public UUID getBusinessId() { return businessId; }
    public void setBusinessId(UUID businessId) { this.businessId = businessId; }
    public UUID getBranchId() { return branchId; }
    public void setBranchId(UUID branchId) { this.branchId = branchId; }
    public String getBusinessName() { return businessName; }
    public void setBusinessName(String businessName) { this.businessName = businessName; }
    public String getBranchName() { return branchName; }
    public void setBranchName(String branchName) { this.branchName = branchName; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public String getTableOrAreaCode() { return tableOrAreaCode; }
    public void setTableOrAreaCode(String tableOrAreaCode) { this.tableOrAreaCode = tableOrAreaCode; }
}
