package com.cxshield.backend.dto;

import java.time.Instant;

public class ReferralResponseDto {

    private String referralCode;
    private String referralUrl;
    private Instant createdAt;

    public ReferralResponseDto() {
    }

    public ReferralResponseDto(String referralCode, String referralUrl, Instant createdAt) {
        this.referralCode = referralCode;
        this.referralUrl = referralUrl;
        this.createdAt = createdAt;
    }

    public String getReferralCode() {
        return referralCode;
    }

    public void setReferralCode(String referralCode) {
        this.referralCode = referralCode;
    }

    public String getReferralUrl() {
        return referralUrl;
    }

    public void setReferralUrl(String referralUrl) {
        this.referralUrl = referralUrl;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }
}
