package com.cxshield.backend.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.time.Instant;
import java.util.UUID;

@JsonIgnoreProperties(ignoreUnknown = true)
@JsonInclude(JsonInclude.Include.NON_NULL)
public class Referral {
    @JsonProperty("id")
    private UUID id;

    @JsonProperty("referrer_customer_id")
    private UUID referrerCustomerId;

    @JsonProperty("business_id")
    private UUID businessId;

    @JsonProperty("branch_id")
    private UUID branchId;

    @JsonProperty("code")
    private String code;

    @JsonProperty("share_channel")
    private String shareChannel;

    @JsonProperty("referee_customer_id")
    private UUID refereeCustomerId;

    @JsonProperty("status")
    private String status;

    @JsonProperty("referrer_voucher_id")
    private UUID referrerVoucherId;

    @JsonProperty("referee_voucher_id")
    private UUID refereeVoucherId;

    @JsonProperty("created_at")
    private Instant createdAt;

    @JsonProperty("updated_at")
    private Instant updatedAt;

    public Referral() {
        this.id = UUID.randomUUID();
        this.status = "PENDING";
        this.createdAt = Instant.now();
        this.updatedAt = Instant.now();
    }

    public Referral(UUID id, UUID referrerCustomerId, String code, String shareChannel,
                    UUID refereeCustomerId, String status, UUID referrerVoucherId, UUID refereeVoucherId) {
        this.id = id != null ? id : UUID.randomUUID();
        this.referrerCustomerId = referrerCustomerId;
        this.code = code;
        this.shareChannel = shareChannel;
        this.refereeCustomerId = refereeCustomerId;
        this.status = status != null ? status : "PENDING";
        this.referrerVoucherId = referrerVoucherId;
        this.refereeVoucherId = refereeVoucherId;
        this.createdAt = Instant.now();
        this.updatedAt = Instant.now();
    }

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }

    public UUID getReferrerCustomerId() { return referrerCustomerId; }
    public void setReferrerCustomerId(UUID referrerCustomerId) { this.referrerCustomerId = referrerCustomerId; }

    public String getCode() { return code; }
    public void setCode(String code) { this.code = code; }

    public String getShareChannel() { return shareChannel; }
    public void setShareChannel(String shareChannel) { this.shareChannel = shareChannel; }

    public UUID getRefereeCustomerId() { return refereeCustomerId; }
    public void setRefereeCustomerId(UUID refereeCustomerId) { this.refereeCustomerId = refereeCustomerId; }

    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }

    public UUID getReferrerVoucherId() { return referrerVoucherId; }
    public void setReferrerVoucherId(UUID referrerVoucherId) { this.referrerVoucherId = referrerVoucherId; }

    public UUID getRefereeVoucherId() { return refereeVoucherId; }
    public void setRefereeVoucherId(UUID refereeVoucherId) { this.refereeVoucherId = refereeVoucherId; }

    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }

    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }

    @Deprecated
    @JsonIgnore
    public UUID getSurveySessionId() { return null; }

    @Deprecated
    @JsonIgnore
    public void setSurveySessionId(UUID surveySessionId) { }

    @Deprecated
    @JsonIgnore
    public String getReferralCode() { return code; }

    @Deprecated
    @JsonIgnore
    public void setReferralCode(String referralCode) { this.code = referralCode; }

    public UUID getBusinessId() { return businessId; }
    public void setBusinessId(UUID businessId) { this.businessId = businessId; }

    public UUID getBranchId() { return branchId; }
    public void setBranchId(UUID branchId) { this.branchId = branchId; }
}