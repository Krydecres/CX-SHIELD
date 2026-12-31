package com.cxshield.backend.service.impl;

import com.cxshield.backend.brand.BrandSettingsRepository;
import com.cxshield.backend.brand.BrandSettingsRepository.BrandSettingsRow;
import com.cxshield.backend.common.ApiException;
import com.cxshield.backend.dto.*;
import com.cxshield.backend.entity.*;
import com.cxshield.backend.repository.*;
import com.cxshield.backend.reward.SurveyRewardIssuer;
import com.cxshield.backend.reward.dto.RewardAwardDto;
import com.cxshield.backend.service.SurveyService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class SurveyServiceImpl implements SurveyService {

    private static final Logger log = LoggerFactory.getLogger(SurveyServiceImpl.class);

    private final QrCodeRepository qrCodeRepository;
    private final BranchRepository branchRepository;
    private final BusinessRepository businessRepository;
    private final SurveySessionRepository surveySessionRepository;
    private final SurveyResponseRepository surveyResponseRepository;
    private final ReviewPlatformRepository reviewPlatformRepository;
    private final RoutingRuleRepository routingRuleRepository;
    private final ReviewKeywordRepository reviewKeywordRepository;
    private final SurveyRewardIssuer surveyRewardIssuer;
    private final BrandSettingsRepository brandSettingsRepository;

    @Autowired(required = false)
    private org.springframework.context.ApplicationEventPublisher eventPublisher;

    /** E10.2: mở khảo sát từ QR trên bill POS. Không bắt buộc (test đơn vị tạo service không có POS). */
    @Autowired(required = false)
    private com.cxshield.backend.pos.PosSurveyService posSurveyService;

    public SurveyServiceImpl(
            QrCodeRepository qrCodeRepository,
            BranchRepository branchRepository,
            BusinessRepository businessRepository,
            SurveySessionRepository surveySessionRepository,
            SurveyResponseRepository surveyResponseRepository,
            @Qualifier("surveyReviewPlatformRepository") ReviewPlatformRepository reviewPlatformRepository,
            RoutingRuleRepository routingRuleRepository,
            ReviewKeywordRepository reviewKeywordRepository) {
        this(qrCodeRepository, branchRepository, businessRepository, surveySessionRepository,
                surveyResponseRepository, reviewPlatformRepository, routingRuleRepository,
                reviewKeywordRepository, null, null);
    }

    public SurveyServiceImpl(
            QrCodeRepository qrCodeRepository,
            BranchRepository branchRepository,
            BusinessRepository businessRepository,
            SurveySessionRepository surveySessionRepository,
            SurveyResponseRepository surveyResponseRepository,
            @Qualifier("surveyReviewPlatformRepository") ReviewPlatformRepository reviewPlatformRepository,
            RoutingRuleRepository routingRuleRepository,
            ReviewKeywordRepository reviewKeywordRepository,
            SurveyRewardIssuer surveyRewardIssuer) {
        this(qrCodeRepository, branchRepository, businessRepository, surveySessionRepository,
                surveyResponseRepository, reviewPlatformRepository, routingRuleRepository,
                reviewKeywordRepository, null, surveyRewardIssuer);
    }

    @Autowired
    public SurveyServiceImpl(
            QrCodeRepository qrCodeRepository,
            BranchRepository branchRepository,
            BusinessRepository businessRepository,
            SurveySessionRepository surveySessionRepository,
            SurveyResponseRepository surveyResponseRepository,
            @Qualifier("surveyReviewPlatformRepository") ReviewPlatformRepository reviewPlatformRepository,
            RoutingRuleRepository routingRuleRepository,
            ReviewKeywordRepository reviewKeywordRepository,
            BrandSettingsRepository brandSettingsRepository,
            SurveyRewardIssuer surveyRewardIssuer) {
        this.qrCodeRepository = qrCodeRepository;
        this.branchRepository = branchRepository;
        this.businessRepository = businessRepository;
        this.surveySessionRepository = surveySessionRepository;
        this.surveyResponseRepository = surveyResponseRepository;
        this.reviewPlatformRepository = reviewPlatformRepository;
        this.routingRuleRepository = routingRuleRepository;
        this.reviewKeywordRepository = reviewKeywordRepository;
        this.surveyRewardIssuer = surveyRewardIssuer;
        this.brandSettingsRepository = brandSettingsRepository;
    }

    @Override
    public SurveyInitResponseDto getOrInitSession(String qrCodeValue, String clientIp, String userAgent) {
        log.info("Khách quét mã QR: {}", qrCodeValue);

        if (qrCodeValue == null || qrCodeValue.trim().isEmpty()) {
            throw new IllegalArgumentException("Mã QR không hợp lệ hoặc bị trống");
        }

        // 1. Tìm mã QR trong CSDL Supabase; không có thì thử mã QR trên bill POS (E10.2: {prefix}.{mã hoá đơn})
        String code = qrCodeValue.trim();
        java.util.Optional<QrCode> found = qrCodeRepository.findByCode(code);
        com.cxshield.backend.pos.PosSurveyService.BillSession bill = null;
        if (found.isEmpty() && posSurveyService != null) {
            bill = posSurveyService.resolveBillCode(code).orElse(null);
        }
        if (found.isEmpty() && bill == null) {
            throw new IllegalArgumentException("Mã QR không tồn tại trong hệ thống: " + qrCodeValue);
        }
        UUID qrCodeId = found.isPresent() ? found.get().getId() : bill.qrCodeId();
        UUID qrBranchId = found.isPresent() ? found.get().getBranchId() : bill.branchId();
        String qrName = found.isPresent() ? found.get().getName()
                : (bill.tableCode() != null && !bill.tableCode().isBlank() ? bill.tableCode() : "Hoá đơn");
        String publicCode = found.isPresent() ? found.get().getCode() : code;

        // 2. Tìm chi nhánh & cơ sở tương ứng
        Branch branch = branchRepository.findById(qrBranchId)
                .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy chi nhánh cho mã QR này"));
        Business business = businessRepository.findById(branch.getBusinessId())
                .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy cơ sở kinh doanh"));

        if ("SUSPENDED".equalsIgnoreCase(business.getStatus())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "BUSINESS_SUSPENDED",
                    "Cơ sở đang bị tạm khoá. Vui lòng liên hệ quản trị viên.");
        }

        // 3. Tạo survey_session mới ghi nhận lượt quét vào Supabase
        SurveySession session = new SurveySession();
        session.setBusinessId(business.getId());
        session.setBranchId(branch.getId());
        session.setQrCodeId(qrCodeId);
        session.setTableOrAreaCode(qrName);
        if (bill != null) {
            session.setPosTransactionId(bill.transactionId());
        }
        session.setClientIp(clientIp);
        session.setUserAgent(userAgent);
        surveySessionRepository.save(session);

        // 4. Trả về DTO khởi tạo cho màn hình M1-01
        SurveyInitResponseDto dto = new SurveyInitResponseDto();
        dto.setSessionId(session.getId());
        dto.setBusinessId(business.getId());
        dto.setBranchId(branch.getId());
        dto.setQrCode(publicCode);
        dto.setBusinessName(business.getDisplayName());
        dto.setBranchName(branch.getName());
        dto.setBranchAddress(branch.getAddress());
        dto.setTableOrAreaCode(qrName);
        BrandSettingsRow brandSettings = brandSettingsRepository != null
                ? brandSettingsRepository.findByBusinessId(business.getId()).orElse(null)
                : null;
        dto.setLogoUrl(brandSettings != null && brandSettings.logoUrl() != null
                ? brandSettings.logoUrl()
                : business.getLogoUrl());
        dto.setPrimaryColor(brandSettings != null && brandSettings.primaryColor() != null
                ? brandSettings.primaryColor()
                : business.getPrimaryColor());
        dto.setThankYouMessage(brandSettings != null ? brandSettings.thankYouMessage() : null);
        dto.setHotline(branch.getHotline());

        return dto;
    }

    @Override
    public RateResultDto submitRating(RateRequestDto requestDto) {
        if (requestDto.getSessionId() == null) {
            throw new IllegalArgumentException("Session ID không được để trống");
        }
        if (requestDto.getStarRating() < 1 || requestDto.getStarRating() > 5) {
            throw new IllegalArgumentException("Đánh giá sao phải từ 1 đến 5");
        }

        SurveySession session = surveySessionRepository.findById(requestDto.getSessionId())
                .orElseThrow(() -> new IllegalArgumentException("Phiên khảo sát không tồn tại hoặc đã hết hạn"));

        int stars = requestDto.getStarRating();
        UUID businessId = session.getBusinessId();

        // E4.3: Đọc quy tắc phân luồng cảm xúc theo cơ sở từ routing_rules
        RoutingRule routingRule = routingRuleRepository != null
                ? routingRuleRepository.findByBusinessId(businessId).orElse(new RoutingRule(businessId, 4, 5, true))
                : new RoutingRule(businessId, 4, 5, true);

        boolean isPositive = routingRule.isSatisfied(stars);
        String sentimentGroup = isPositive ? "SATISFIED" : "UNSATISFIED";

        // Cập nhật trạng thái phiên khảo sát về đúng enum session_status: COMPLETED
        session.setStatus("COMPLETED");
        session.setCompletedAt(Instant.now());
        session.setUpdatedAt(Instant.now());
        surveySessionRepository.save(session);
        if (posSurveyService != null && session.getPosTransactionId() != null) {
            posSurveyService.markRated(session.getPosTransactionId());
        }

        // E21.2 (SCRUM-302): chọn kênh đánh giá theo tỷ lệ % ngay khi chấm 4–5 sao và lưu review_platform_id
        // vào survey_responses để lần bấm chuyển hướng kế tiếp đi đúng kênh đã hiển thị trên M1-02.
        ReviewPlatform platform = selectReviewPlatform(session.getBranchId()).orElse(null);

        // Lưu bản ghi kết quả đánh giá survey_responses vào Supabase
        SurveyResponse response = new SurveyResponse();
        response.setBusinessId(session.getBusinessId());
        response.setSessionId(session.getId());
        response.setStarRating(stars);
        response.setSentimentGroup(sentimentGroup);
        if (isPositive && platform != null && platform.getId() != null) {
            response.setReviewPlatformId(platform.getId());
        }
        response.setRatedAt(Instant.now());
        response.setUpdatedAt(Instant.now());
        surveyResponseRepository.save(response);

        if (eventPublisher != null) {
            eventPublisher.publishEvent(new com.cxshield.backend.event.ReviewSubmittedEvent(
                    response.getId(),
                    session.getBranchId(),
                    session.getBusinessId(),
                    stars,
                    response.getRatedAt()));
        }

        // Lấy hotline chi nhánh nếu có khiếu nại khẩn
        String hotline = null;
        Branch branch = branchRepository.findById(session.getBranchId()).orElse(null);
        if (branch != null && branch.getHotline() != null) {
            hotline = branch.getHotline();
        }

        // E4.3: Lấy danh sách từ khóa gợi ý SEO đang kích hoạt cho màn M1-02
        List<String> keywords = List.of();
        if (reviewKeywordRepository != null) {
            keywords = reviewKeywordRepository.findByBusinessIdAndActiveTrue(businessId)
                    .stream()
                    .map(ReviewKeyword::getKeyword)
                    .collect(Collectors.toList());
        }

        if (keywords.isEmpty()) {
            keywords = List.of(
                    "Cà phê đậm đà ngon",
                    "Không gian ấm cúng, view đẹp",
                    "Nhân viên nhiệt tình, chu đáo",
                    "Phục vụ nhanh chóng"
            );
        }

        RateResultDto result = new RateResultDto();
        result.setResponseId(response.getId());
        result.setSessionId(session.getId());
        result.setStarRating(stars);
        result.setSentimentGroup(sentimentGroup);
        result.setHotline(hotline);
        result.setSuggestedKeywords(keywords);
        result.setPublicReviewEnabled(routingRule.isPublicReviewEnabled());

        // SCRUM-611: không dùng fallback Place ID giả khi chi nhánh chưa cấu hình Google Maps —
        // reviewDirectUrl để trống để frontend hiển thị thông báo chưa cấu hình và cho bỏ qua.
        String platformLabel = displayPlatformName(platform);
        result.setReviewDirectUrl(platform != null ? platform.getReviewDirectUrl() : null);
        result.setPlaceName(platform != null ? platform.getPlaceName() : null);
        result.setPlatformName(platformLabel);
        result.setReviewPlatformId(platform != null ? platform.getId() : null);
        if (surveyRewardIssuer != null) {
            try {
                surveyRewardIssuer.award(session).ifPresent(result::setRewardAward);
            } catch (Exception ex) {
                log.warn("Không thể phát hành voucher cho session {}: {}", session.getId(), ex.getMessage());
            }
        }

        if (isPositive) {
            result.setTargetScreen("M1-02");
            result.setAllowUrgentCall(false);
            result.setMessage("Cảm ơn bạn đã hài lòng! Hãy chia sẻ trải nghiệm tuyệt vời lên " + platformLabel + ".");
            String reviewUrl = platform != null && platform.getReviewDirectUrl() != null
                    && !platform.getReviewDirectUrl().isBlank()
                    ? platform.getReviewDirectUrl() : null;
            result.setGoogleReviewUrl(reviewUrl);
        } else {
            result.setTargetScreen("M1-04");
            result.setAllowUrgentCall(stars == 1);
            result.setMessage(stars == 1
                    ? "Rất tiếc vì bạn chưa hài lòng. Bạn có thể gửi góp ý riêng hoặc gọi trực tiếp quản lý để được hỗ trợ ngay tại bàn."
                    : "Rất tiếc vì trải nghiệm chưa trọn vẹn. Hãy góp ý để chúng tôi cải thiện ngay nhé.");
        }

        return result;
    }

    @Override
    public PublicBypassResponseDto recordPublicBypass(PublicBypassRequestDto requestDto) {
        if (requestDto.getResponseId() == null) {
            throw new IllegalArgumentException("Response ID không được để trống");
        }

        SurveyResponse response = surveyResponseRepository.findById(requestDto.getResponseId())
                .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy kết quả đánh giá"));

        SurveySession session = surveySessionRepository.findById(response.getSessionId())
                .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy phiên khảo sát tương ứng"));

        UUID branchId = session.getBranchId();

        // E1.4: Cập nhật CSDL survey_responses
        response.setPublicBypass(true);
        response.setRedirectClickedAt(Instant.now());
        response.setUpdatedAt(Instant.now());

        // Gắn platform đánh giá (theo tỷ lệ phân bổ)
        ReviewPlatform platform = selectReviewPlatform(branchId).orElse(null);
        if (platform != null) {
            response.setReviewPlatformId(platform.getId());
        }

        surveyResponseRepository.save(response);
        log.info("Khách chọn lối đi đánh giá công khai Google Maps (Response ID: {})", response.getId());

        String reviewUrl = platform != null && platform.getReviewDirectUrl() != null
                ? platform.getReviewDirectUrl()
                : "https://maps.google.com";
        String platformName = displayPlatformName(platform);
        String placeName = platform != null ? platform.getPlaceName() : "";
        UUID platformId = platform != null ? platform.getId() : null;

        return new PublicBypassResponseDto(
                requestDto.getResponseId(),
                true,
                response.getRedirectClickedAt(),
                platformId,
                platformName,
                reviewUrl,
                placeName,
                "Chuyển tiếp tới trang đánh giá công khai " + platformName + " của cơ sở"
        );
    }

    @Override
    public GoogleRedirectResponseDto recordGoogleRedirect(GoogleRedirectRequestDto requestDto) {
        if (requestDto == null || requestDto.responseId() == null) {
            throw new IllegalArgumentException("Response ID không được để trống");
        }

        // SCRUM-611: kiểm tra phiên tồn tại trước khi ghi redirect; thiếu phiên trả 404 sạch
        // thay vì để FK violation (23503) nổi lên thành lỗi thượng nguồn.
        SurveyResponse response = surveyResponseRepository.findById(requestDto.responseId())
                .orElseThrow(() -> ApiException.notFound("SESSION_NOT_FOUND", "Không tìm thấy kết quả khảo sát"));

        SurveySession session = surveySessionRepository.findById(response.getSessionId())
                .orElseThrow(() -> ApiException.notFound("SESSION_NOT_FOUND", "Không tìm thấy phiên khảo sát tương ứng"));

        // SCRUM-302 (E21.2): ưu tiên giữ đúng kênh đã phân luồng ở bước chấm sao (review_platform_id)
        // để khớp 100% với nút hiển thị trên M1-02; chỉ chọn lại theo tỷ lệ nếu chưa có hoặc kênh đã tắt.
        ReviewPlatform platform = resolvePlatformForResponse(session.getBranchId(), response.getReviewPlatformId())
                .orElseThrow(() -> ApiException.badRequest("GOOGLE_MAPS_NOT_CONFIGURED",
                        "Cơ sở chưa cấu hình liên kết đánh giá Google Maps"));
        if (platform.getId() == null || platform.getReviewDirectUrl() == null
                || platform.getReviewDirectUrl().isBlank()) {
            throw ApiException.badRequest("GOOGLE_MAPS_NOT_CONFIGURED",
                    "Cơ sở chưa cấu hình liên kết đánh giá Google Maps");
        }

        response.setRedirectClickedAt(Instant.now());
        response.setReviewPlatformId(platform.getId());
        response.setUpdatedAt(Instant.now());
        try {
            surveyResponseRepository.save(response);
        } catch (com.cxshield.backend.db.DatabaseException ex) {
            if (ex.isForeignKeyViolation()) {
                throw ApiException.notFound("SESSION_NOT_FOUND", "Không tìm thấy phiên khảo sát tương ứng");
            }
            throw ex;
        }

        String platformLabel = displayPlatformName(platform);
        log.info("Khách 4-5 sao bấm chuyển tiếp sang {} (Response ID: {})", platformLabel, response.getId());

        return new GoogleRedirectResponseDto(
                response.getId(),
                response.getRedirectClickedAt(),
                platform.getId(),
                platformLabel,
                platform.getReviewDirectUrl(),
                platform.getPlaceName(),
                "Chuyển hướng đến trang viết đánh giá " + platformLabel + " thành công"
        );
    }

    private static String displayPlatformName(ReviewPlatform platform) {
        if (platform == null || platform.getPlatformName() == null || platform.getPlatformName().isBlank()) {
            return "Google Maps";
        }
        String name = platform.getPlatformName().trim();
        return "GOOGLE".equalsIgnoreCase(name) ? "Google Maps" : name;
    }

    @Override
    public SurveySession getSession(UUID sessionId) {
        return surveySessionRepository.findById(sessionId)
                .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy phiên khảo sát"));
    }

    @Override
    public SurveySessionPublicDto getPublicSession(UUID sessionId) {
        SurveySession session = getSession(sessionId);
        String businessName = null;
        String branchName = null;
        try {
            if (session.getBusinessId() != null && businessRepository != null) {
                businessName = businessRepository.findById(session.getBusinessId())
                        .map(Business::getDisplayName).orElse(null);
            }
        } catch (RuntimeException ignored) {
            // best-effort: thiếu tên cơ sở không được làm hỏng endpoint công khai
        }
        try {
            if (session.getBranchId() != null && branchRepository != null) {
                branchName = branchRepository.findById(session.getBranchId())
                        .map(Branch::getName).orElse(null);
            }
        } catch (RuntimeException ignored) {
            // best-effort
        }
        return new SurveySessionPublicDto(
                session.getId(),
                session.getBusinessId(),
                session.getBranchId(),
                businessName,
                branchName,
                session.getStatus(),
                session.getTableOrAreaCode());
    }

    Optional<ReviewPlatform> resolvePlatformForResponse(UUID branchId, UUID preferredPlatformId) {
        if (preferredPlatformId != null) {
            List<ReviewPlatform> activePlatforms = reviewPlatformRepository.findAllActiveByBranchId(branchId);
            if (activePlatforms != null) {
                Optional<ReviewPlatform> matched = activePlatforms.stream()
                        .filter(p -> preferredPlatformId.equals(p.getId()))
                        .findFirst();
                if (matched.isPresent()) {
                    return matched;
                }
            }
        }
        return selectReviewPlatform(branchId);
    }

    Optional<ReviewPlatform> selectReviewPlatform(UUID branchId) {
        List<ReviewPlatform> activePlatforms = reviewPlatformRepository.findAllActiveByBranchId(branchId);
        if (activePlatforms == null || activePlatforms.isEmpty()) {
            return reviewPlatformRepository.findByBranchId(branchId);
        }
        return selectWeightedPlatform(activePlatforms, java.util.concurrent.ThreadLocalRandom.current().nextDouble());
    }

    static Optional<ReviewPlatform> selectWeightedPlatform(List<ReviewPlatform> platforms, double randomUnit) {
        if (platforms == null || platforms.isEmpty()) {
            return Optional.empty();
        }
        double totalWeight = 0.0;
        for (ReviewPlatform p : platforms) {
            if (p.getRoutingWeightPercent() != null && p.getRoutingWeightPercent().doubleValue() > 0) {
                totalWeight += p.getRoutingWeightPercent().doubleValue();
            }
        }
        if (totalWeight <= 0.0) {
            return Optional.of(platforms.get(0));
        }
        double threshold = randomUnit * totalWeight;
        double cumulative = 0.0;
        for (ReviewPlatform p : platforms) {
            double weight = p.getRoutingWeightPercent() != null ? Math.max(0.0, p.getRoutingWeightPercent().doubleValue()) : 0.0;
            cumulative += weight;
            if (threshold < cumulative) {
                return Optional.of(p);
            }
        }
        return Optional.of(platforms.get(platforms.size() - 1));
    }
}
