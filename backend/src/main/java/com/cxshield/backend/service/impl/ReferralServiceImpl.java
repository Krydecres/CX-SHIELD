package com.cxshield.backend.service.impl;

import com.cxshield.backend.dto.ReferralResponseDto;
import com.cxshield.backend.entity.QrCode;
import com.cxshield.backend.entity.Referral;
import com.cxshield.backend.entity.SurveySession;
import com.cxshield.backend.repository.QrCodeRepository;
import com.cxshield.backend.repository.ReferralRepository;
import com.cxshield.backend.repository.SurveySessionRepository;
import com.cxshield.backend.service.ReferralService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.security.SecureRandom;
import java.util.Optional;
import java.util.UUID;

@Service
public class ReferralServiceImpl implements ReferralService {

    private static final String CODE_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final int CODE_LENGTH = 10;
    private static final int MAX_CODE_ATTEMPTS = 5;

    private final SurveySessionRepository surveySessionRepository;
    private final QrCodeRepository qrCodeRepository;
    private final ReferralRepository referralRepository;
    private final String frontendUrl;
    private final SecureRandom secureRandom = new SecureRandom();

    public ReferralServiceImpl(
            SurveySessionRepository surveySessionRepository,
            QrCodeRepository qrCodeRepository,
            ReferralRepository referralRepository,
            @Value("${cxshield.frontend.url:http://localhost:3000}") String frontendUrl) {
        this.surveySessionRepository = surveySessionRepository;
        this.qrCodeRepository = qrCodeRepository;
        this.referralRepository = referralRepository;
        this.frontendUrl = frontendUrl != null ? frontendUrl.replaceAll("/+$", "") : "http://localhost:3000";
    }

    @Override
    public ReferralResponseDto getOrCreateReferral(UUID sessionId) {
        if (sessionId == null) {
            throw new IllegalArgumentException("Mã phiên khảo sát không được để trống");
        }

        SurveySession session = surveySessionRepository.findById(sessionId)
                .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy phiên khảo sát"));

        if (!"COMPLETED".equalsIgnoreCase(session.getStatus())) {
            throw new IllegalStateException("Phiên khảo sát chưa hoàn thành");
        }

        QrCode qrCode = session.getQrCodeId() != null
                ? qrCodeRepository.findById(session.getQrCodeId())
                        .orElseThrow(() -> new IllegalStateException("Không tìm thấy mã QR của phiên khảo sát"))
                : null;

        if (qrCode == null || qrCode.getCode() == null || qrCode.getCode().isBlank()) {
            throw new IllegalStateException("Phiên khảo sát không gắn với mã QR hợp lệ");
        }

        UUID referrerCustomerId = session.getCustomerId();
        if (referrerCustomerId == null) {
            throw new IllegalStateException("Phiên khảo sát không có thông tin khách hàng để tạo liên kết giới thiệu");
        }

        Optional<Referral> existing = referralRepository.findByReferrerCustomerId(referrerCustomerId);
        if (existing.isPresent()) {
            return toDto(existing.get(), qrCode.getCode());
        }

        Referral referral = new Referral();
        referral.setReferrerCustomerId(referrerCustomerId);
        referral.setBusinessId(session.getBusinessId());
        referral.setBranchId(session.getBranchId());
        referral.setCode(generateUniqueCode());
        referral.setShareChannel("QR_SURVEY");
        referral.setStatus("PENDING");

        try {
            Referral saved = referralRepository.save(referral);
            return toDto(saved, qrCode.getCode());
        } catch (RuntimeException ex) {
            Optional<Referral> concurrent = referralRepository.findByReferrerCustomerId(referrerCustomerId);
            if (concurrent.isPresent()) {
                return toDto(concurrent.get(), qrCode.getCode());
            }
            throw ex;
        }
    }

    private String generateUniqueCode() {
        for (int attempt = 0; attempt < MAX_CODE_ATTEMPTS; attempt++) {
            StringBuilder sb = new StringBuilder(CODE_LENGTH);
            for (int i = 0; i < CODE_LENGTH; i++) {
                sb.append(CODE_ALPHABET.charAt(secureRandom.nextInt(CODE_ALPHABET.length())));
            }
            String candidate = sb.toString();
            if (referralRepository.findByReferralCode(candidate).isEmpty()) {
                return candidate;
            }
        }
        throw new IllegalStateException("Không thể sinh mã giới thiệu duy nhất");
    }

    private ReferralResponseDto toDto(Referral referral, String qrCode) {
        String url = frontendUrl + "/s/" + qrCode + "?ref=" + referral.getCode();
        return new ReferralResponseDto(referral.getCode(), url, referral.getCreatedAt());
    }
}