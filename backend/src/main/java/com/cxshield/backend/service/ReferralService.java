package com.cxshield.backend.service;

import com.cxshield.backend.dto.ReferralResponseDto;

import java.util.UUID;

public interface ReferralService {

    /**
     * E25.1 - Tạo hoặc lấy link giới thiệu bạn bè cho một phiên khảo sát đã hoàn thành.
     * Idempotent: gọi nhiều lần cùng sessionId trả về cùng một referral.
     */
    ReferralResponseDto getOrCreateReferral(UUID sessionId);
}
