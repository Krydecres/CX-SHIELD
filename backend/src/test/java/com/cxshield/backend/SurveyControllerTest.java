package com.cxshield.backend;

import com.cxshield.backend.common.ApiException;
import com.cxshield.backend.common.ApiResponse;
import com.cxshield.backend.common.GlobalExceptionHandler;
import com.cxshield.backend.controller.SurveyController;
import com.cxshield.backend.dto.*;
import com.cxshield.backend.entity.Branch;
import com.cxshield.backend.entity.Business;
import com.cxshield.backend.entity.QrCode;
import com.cxshield.backend.entity.ReviewPlatform;
import com.cxshield.backend.entity.SurveyResponse;
import com.cxshield.backend.entity.SurveySession;
import com.cxshield.backend.repository.BranchRepository;
import com.cxshield.backend.repository.BusinessRepository;
import com.cxshield.backend.repository.QrCodeRepository;
import com.cxshield.backend.repository.ReviewPlatformRepository;
import com.cxshield.backend.repository.ReviewKeywordRepository;
import com.cxshield.backend.repository.RoutingRuleRepository;
import com.cxshield.backend.repository.SurveyResponseRepository;
import com.cxshield.backend.repository.SurveySessionRepository;
import com.cxshield.backend.reward.SurveyRewardIssuer;
import com.cxshield.backend.reward.dto.RewardAwardDto;
import com.cxshield.backend.service.ReferralService;
import com.cxshield.backend.service.SurveyService;
import com.cxshield.backend.service.impl.SurveyServiceImpl;
import com.cxshield.backend.db.Db;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class SurveyControllerTest {

    private static final UUID BUSINESS_ID = UUID.fromString("a0eebc99-9c0b-4ef8-bb6d-6bb9bd380a11");
    private static final UUID BRANCH_ID = UUID.fromString("b0eebc99-9c0b-4ef8-bb6d-6bb9bd380a22");
    private static final UUID QR_ID = UUID.fromString("c0eebc99-9c0b-4ef8-bb6d-6bb9bd380a33");
    private static final UUID PLATFORM_ID = UUID.fromString("d0eebc99-9c0b-4ef8-bb6d-6bb9bd380a44");

    private Db supabase;
    private SurveyService surveyService;
    private SurveyController surveyController;
    private SurveyResponseRepository surveyResponseRepository;
    private SurveySessionRepository surveySessionRepository;
    private SurveyRewardIssuer surveyRewardIssuer;

    private final Map<UUID, SurveySession> sessionStore = new ConcurrentHashMap<>();
    private final Map<UUID, SurveyResponse> responseStore = new ConcurrentHashMap<>();

    @BeforeEach
    void setUp() {
        supabase = mock(Db.class);
        when(supabase.service()).thenReturn(Db.Session.SERVICE);
        // Giữ lại entity gốc trong map cột để kiểm tra dữ liệu được ghi.
        when(supabase.columns(any())).thenAnswer(invocation -> Map.of("__entity", invocation.getArgument(0)));
        sessionStore.clear();
        responseStore.clear();

        // 1. Dữ liệu mẫu QrCode
        QrCode qrCode = new QrCode(QR_ID, BRANCH_ID, "MC-B04", "TABLE", "Bàn 04", "ACTIVE");
        when(supabase.one(any(), eq(QrCode.class), contains("where code = ?"), eq("MC-B04")))
                .thenReturn(Optional.of(qrCode));
        when(supabase.one(any(), eq(QrCode.class), contains("where id = ?"), eq(QR_ID)))
                .thenReturn(Optional.of(qrCode));

        // 2. Dữ liệu mẫu Branch
        Branch branch = new Branch(BRANCH_ID, BUSINESS_ID, "CN-Q1", "Chi nhánh Quận 1 - Đồng Khởi",
                "123 Đường Đồng Khởi, Bến Nghé, Quận 1, TP. Hồ Chí Minh", "02838221122", "ACTIVE");
        when(supabase.one(any(), eq(Branch.class), anyString(), eq(BRANCH_ID)))
                .thenReturn(Optional.of(branch));

        // 3. Dữ liệu mẫu Business
        Business business = new Business(BUSINESS_ID, "Maison Coffee & Bistro", "Maison Coffee & Bistro",
                "F&B", "0901234567", "https://example.com/logo.png", "#2C1810", "0312345678", "maison-coffee", "ACTIVE");
        when(supabase.one(any(), eq(Business.class), anyString(), eq(BUSINESS_ID)))
                .thenReturn(Optional.of(business));

        // 4. Dữ liệu mẫu ReviewPlatform
        ReviewPlatform platform = new ReviewPlatform(PLATFORM_ID, BRANCH_ID, "Google Maps",
                "SMOKE-PLACE-ID", "https://search.google.com/local/writereview?placeid=SMOKE-PLACE-ID",
                "Maison Coffee & Bistro - Đồng Khởi", "123 Đường Đồng Khởi, Bến Nghé, Quận 1, TP. Hồ Chí Minh");
        when(supabase.one(any(), eq(ReviewPlatform.class), contains("where branch_id = ?"), eq(BRANCH_ID)))
                .thenReturn(Optional.of(platform));
        when(supabase.list(any(), eq(ReviewPlatform.class), contains("where branch_id = ?"), eq(BRANCH_ID)))
                .thenReturn(List.of(platform));

        // 5. Mock lưu trữ survey_sessions
        doAnswer(invocation -> {
            Map<String, Object> columns = invocation.getArgument(3);
            SurveySession s = (SurveySession) columns.get("__entity");
            sessionStore.put(s.getId(), s);
            return 1;
        }).when(supabase).upsert(any(), eq("survey_sessions"), eq("id"), anyMap());

        when(supabase.one(any(), eq(SurveySession.class), anyString(), any()))
                .thenAnswer(invocation -> Optional.ofNullable(sessionStore.get((UUID) invocation.getArgument(3))));

        // 6. Mock lưu trữ survey_responses
        doAnswer(invocation -> {
            Map<String, Object> columns = invocation.getArgument(3);
            SurveyResponse r = (SurveyResponse) columns.get("__entity");
            responseStore.put(r.getId(), r);
            return 1;
        }).when(supabase).upsert(any(), eq("survey_responses"), eq("id"), anyMap());

        when(supabase.one(any(), eq(SurveyResponse.class), anyString(), any()))
                .thenAnswer(invocation -> Optional.ofNullable(responseStore.get((UUID) invocation.getArgument(3))));

        QrCodeRepository qrCodeRepository = new QrCodeRepository(supabase);
        BranchRepository branchRepository = new BranchRepository(supabase);
        BusinessRepository businessRepository = new BusinessRepository(supabase);
        surveySessionRepository = new SurveySessionRepository(supabase);
        surveyResponseRepository = new SurveyResponseRepository(supabase);
        ReviewPlatformRepository reviewPlatformRepository = new ReviewPlatformRepository(supabase);
        RoutingRuleRepository routingRuleRepository = new RoutingRuleRepository();
        ReviewKeywordRepository reviewKeywordRepository = new ReviewKeywordRepository();
        surveyRewardIssuer = mock(SurveyRewardIssuer.class);
        when(surveyRewardIssuer.award(any(SurveySession.class))).thenReturn(java.util.Optional.empty());

        surveyService = new SurveyServiceImpl(
                qrCodeRepository,
                branchRepository,
                businessRepository,
                surveySessionRepository,
                surveyResponseRepository,
                reviewPlatformRepository,
                routingRuleRepository,
                reviewKeywordRepository,
                surveyRewardIssuer
        );
        surveyController = new SurveyController(surveyService);
    }

    @Test
    @DisplayName("E1.1: Quét mã QR nhận diện cơ sở Maison Coffee & Bistro và Bàn 04, lưu vào Supabase với business_id")
    void testScanQrCode() {
        SurveyInitResponseDto dto = surveyService.getOrInitSession("MC-B04", "127.0.0.1", "Mobile Safari");

        assertNotNull(dto);
        assertNotNull(dto.getSessionId());
        assertEquals("Maison Coffee & Bistro", dto.getBusinessName());
        assertEquals("Bàn 04", dto.getTableOrAreaCode());
        assertEquals("Chi nhánh Quận 1 - Đồng Khởi", dto.getBranchName());

        // Kiểm tra phiên khảo sát đã được lưu vào Supabase với business_id và status STARTED
        SurveySession saved = sessionStore.get(dto.getSessionId());
        assertNotNull(saved);
        assertEquals(BUSINESS_ID, saved.getBusinessId());
        assertEquals(BRANCH_ID, saved.getBranchId());
        assertEquals(QR_ID, saved.getQrCodeId());
        assertEquals("STARTED", saved.getStatus());
    }

    @Test
    @DisplayName("SCRUM-551: GET session trả DTO công khai — có tên cơ sở/chi nhánh nhưng không lộ client_ip/user_agent/recaptcha_score")
    void testGetPublicSessionDoesNotLeakSensitiveFields() throws Exception {
        SurveyInitResponseDto init = surveyService.getOrInitSession("MC-B04", "203.0.113.7", "SecretAgent/9-test");

        SurveySessionPublicDto dto = surveyController.getSession(init.getSessionId()).getData();

        assertNotNull(dto);
        assertEquals(init.getSessionId(), dto.getSessionId());
        assertEquals(BUSINESS_ID, dto.getBusinessId());
        assertEquals(BRANCH_ID, dto.getBranchId());
        assertEquals("Maison Coffee & Bistro", dto.getBusinessName());
        assertEquals("Chi nhánh Quận 1 - Đồng Khởi", dto.getBranchName());
        assertEquals("STARTED", dto.getStatus());
        assertEquals("Bàn 04", dto.getTableOrAreaCode());

        String json = new com.fasterxml.jackson.databind.ObjectMapper().writeValueAsString(dto);
        assertFalse(json.contains("clientIp"), json);
        assertFalse(json.contains("client_ip"), json);
        assertFalse(json.contains("userAgent"), json);
        assertFalse(json.contains("user_agent"), json);
        assertFalse(json.contains("recaptchaScore"), json);
        assertFalse(json.contains("recaptcha_score"), json);
        assertFalse(json.contains("203.0.113.7"), json);
        assertFalse(json.contains("SecretAgent"), json);
        assertTrue(json.contains("businessName"), json);
    }

    @Test
    @DisplayName("SCRUM-551: session không tồn tại vẫn báo lỗi rõ ràng qua getPublicSession")
    void testGetPublicSessionUnknownThrows() {
        assertThrows(IllegalArgumentException.class, () ->
                surveyService.getPublicSession(UUID.randomUUID()));
    }

    @Test
    @DisplayName("D6-10: Cơ sở SUSPENDED không được khởi tạo phiên khảo sát QR")
    void testScanQrCodeForSuspendedBusinessIsBlocked() {
        Business suspended = new Business(BUSINESS_ID, "Maison Coffee & Bistro", "Maison Coffee & Bistro",
                "F&B", "0901234567", null, "#2C1810", null, "maison-coffee", "SUSPENDED");
        when(supabase.one(any(), eq(Business.class), anyString(), eq(BUSINESS_ID)))
                .thenReturn(Optional.of(suspended));

        ApiException ex = assertThrows(ApiException.class, () ->
                surveyService.getOrInitSession("MC-B04", "127.0.0.1", "Mobile Safari"));

        assertEquals(403, ex.getStatus().value());
        assertEquals("BUSINESS_SUSPENDED", ex.getCode());
    }

    @Test
    @DisplayName("E1.1: Quét mã QR không tồn tại trong qr_codes phải báo lỗi")
    void testScanNonExistentQrCodeThrowsException() {
        when(supabase.one(any(), eq(QrCode.class), contains("where code = ?"), eq("INVALID_QR")))
                .thenReturn(Optional.empty());

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class, () ->
                surveyService.getOrInitSession("INVALID_QR", "127.0.0.1", "Mobile Safari"));
        assertTrue(ex.getMessage().contains("Mã QR không tồn tại"));
    }

    @Test
    @DisplayName("E1.1: Đánh giá 5 sao -> phân luồng SATISFIED và điều hướng sang M1-02 (Google Maps)")
    void testSubmitRatingPositive() {
        SurveyInitResponseDto init = surveyService.getOrInitSession("MC-B04", "127.0.0.1", "Mobile Chrome");
        UUID sessionId = init.getSessionId();
        RewardAwardDto expectedAward = new RewardAwardDto(
                UUID.randomUUID(), "Voucher", "DISCOUNT_PERCENT", 20, null, null, "ABCD234567");
        when(surveyRewardIssuer.award(any(SurveySession.class))).thenReturn(java.util.Optional.of(expectedAward));

        RateRequestDto request = new RateRequestDto(sessionId, 5);
        ApiResponse<RateResultDto> response = surveyController.submitRating(request);

        assertTrue(response.isSuccess());
        RateResultDto result = response.getData();
        assertNotNull(result);
        assertEquals(5, result.getStarRating());
        assertEquals("SATISFIED", result.getSentimentGroup());
        assertEquals("M1-02", result.getTargetScreen());
        assertFalse(result.isAllowUrgentCall());
        assertEquals(expectedAward, result.getRewardAward());
        verify(surveyRewardIssuer).award(any(SurveySession.class));

        // Phiên đổi sang COMPLETED
        SurveySession updatedSession = sessionStore.get(sessionId);
        assertNotNull(updatedSession);
        assertEquals("COMPLETED", updatedSession.getStatus());
        assertNotNull(updatedSession.getCompletedAt());

        // Kết quả đánh giá được lưu với business_id
        SurveyResponse savedResp = responseStore.get(result.getResponseId());
        assertNotNull(savedResp);
        assertEquals(BUSINESS_ID, savedResp.getBusinessId());
        assertEquals(sessionId, savedResp.getSessionId());
        assertEquals("SATISFIED", savedResp.getSentimentGroup());
    }

    @Test
    @DisplayName("E1.1: Đánh giá 4 sao -> phân luồng SATISFIED và điều hướng sang M1-02")
    void testSubmitRatingFourStars() {
        SurveyInitResponseDto init = surveyService.getOrInitSession("MC-B04", "127.0.0.1", "Mobile Chrome");
        RateRequestDto request = new RateRequestDto(init.getSessionId(), 4);
        ApiResponse<RateResultDto> response = surveyController.submitRating(request);

        assertTrue(response.isSuccess());
        assertEquals("SATISFIED", response.getData().getSentimentGroup());
        assertEquals("M1-02", response.getData().getTargetScreen());
        verify(surveyRewardIssuer).award(any(SurveySession.class));
    }

    @Test
    @DisplayName("E1.1: Đánh giá 2 hoặc 3 sao -> phân luồng UNSATISFIED và điều hướng sang M1-04 (Góp ý nội bộ)")
    void testSubmitRatingNegative() {
        SurveyInitResponseDto init = surveyService.getOrInitSession("MC-B04", "127.0.0.1", "Mobile Chrome");
        RateRequestDto request = new RateRequestDto(init.getSessionId(), 3);
        ApiResponse<RateResultDto> response = surveyController.submitRating(request);

        assertTrue(response.isSuccess());
        RateResultDto result = response.getData();
        assertEquals(3, result.getStarRating());
        assertEquals("UNSATISFIED", result.getSentimentGroup());
        assertEquals("M1-04", result.getTargetScreen());
        assertFalse(result.isAllowUrgentCall());
        verify(surveyRewardIssuer).award(any(SurveySession.class));
    }

    @Test
    @DisplayName("E1.1: Đánh giá 1 sao -> phân luồng UNSATISFIED, điều hướng sang M1-04 kèm hỗ trợ M1-05 (Hotline/gọi lại)")
    void testSubmitRatingOneStarUrgent() {
        SurveyInitResponseDto init = surveyService.getOrInitSession("MC-B04", "127.0.0.1", "Mobile Chrome");
        RateRequestDto request = new RateRequestDto(init.getSessionId(), 1);
        ApiResponse<RateResultDto> response = surveyController.submitRating(request);

        assertTrue(response.isSuccess());
        RateResultDto result = response.getData();
        assertEquals(1, result.getStarRating());
        assertEquals("UNSATISFIED", result.getSentimentGroup());
        assertEquals("M1-04", result.getTargetScreen());
        assertTrue(result.isAllowUrgentCall());
        assertNotNull(result.getHotline());
    }

    @Test
    @DisplayName("E1.4: Lối đi đánh giá công khai (Chống review gating) cập nhật is_public_bypass và trả link Google Maps")
    void testRecordPublicBypass() {
        // 1. Quét QR và đánh giá 2 sao
        SurveyInitResponseDto init = surveyService.getOrInitSession("MC-B04", "127.0.0.1", "Mobile Chrome");
        RateResultDto rateResult = surveyController.submitRating(new RateRequestDto(init.getSessionId(), 2)).getData();
        UUID responseId = rateResult.getResponseId();

        // 2. Bấm link đánh giá công khai (E1.4 bypass)
        PublicBypassRequestDto bypassDto = new PublicBypassRequestDto(responseId);
        ApiResponse<PublicBypassResponseDto> bypassResponse = surveyController.recordPublicBypass(bypassDto);

        assertTrue(bypassResponse.isSuccess());
        PublicBypassResponseDto data = bypassResponse.getData();
        assertNotNull(data);
        assertTrue(data.isPublicBypass());
        assertNotNull(data.getRedirectClickedAt());
        assertTrue(data.getReviewDirectUrl().contains("writereview"));
        assertEquals("Google Maps", data.getPlatformName());

        // Kiểm tra trong CSDL survey_responses
        Optional<SurveyResponse> saved = surveyResponseRepository.findById(responseId);
        assertTrue(saved.isPresent());
        assertTrue(saved.get().isPublicBypass());
        assertNotNull(saved.get().getRedirectClickedAt());
        assertNotNull(saved.get().getReviewPlatformId());
    }

    @Test
    @DisplayName("E1.4: Gọi bypass với responseId rỗng phải ném ngoại lệ")
    void testRecordPublicBypassWithNullResponseIdThrows() {
        assertThrows(IllegalArgumentException.class, () -> {
            surveyController.recordPublicBypass(new PublicBypassRequestDto(null));
        });
    }

    @Test
    @DisplayName("E1.2: Đánh giá 4 sao trả về màn M1-02, kèm link Google Maps và danh sách từ khóa gợi ý")
    void testSubmitRatingFourStarsReturnsGoogleInfoAndKeywords() {
        SurveyInitResponseDto init = surveyService.getOrInitSession("MC-B04", "127.0.0.1", "Mobile Chrome");
        RateRequestDto request = new RateRequestDto(init.getSessionId(), 4);
        ApiResponse<RateResultDto> response = surveyController.submitRating(request);

        assertTrue(response.isSuccess());
        RateResultDto result = response.getData();
        assertEquals(4, result.getStarRating());
        assertEquals("SATISFIED", result.getSentimentGroup());
        assertEquals("M1-02", result.getTargetScreen());
        assertNotNull(result.getReviewDirectUrl());
        assertTrue(result.getReviewDirectUrl().contains("writereview"));
        assertNotNull(result.getPlaceName());
        assertFalse(result.getSuggestedKeywords().isEmpty());
    }

    @Test
    @DisplayName("E1.2: Ghi nhận lượt bấm chuyển tiếp sang Google Maps (redirect_clicked_at) và trả về link chuẩn Place ID")
    void testRecordGoogleRedirectSuccess() {
        // 1. Quét QR và đánh giá 5 sao
        SurveyInitResponseDto init = surveyService.getOrInitSession("MC-B04", "127.0.0.1", "Mobile Chrome");
        RateResultDto rateResult = surveyController.submitRating(new RateRequestDto(init.getSessionId(), 5)).getData();
        UUID responseId = rateResult.getResponseId();

        // 2. Bấm chuyển tiếp sang Google Maps (E1.2 redirect)
        GoogleRedirectRequestDto redirectDto = new GoogleRedirectRequestDto(responseId);
        ApiResponse<GoogleRedirectResponseDto> redirectResponse = surveyController.recordGoogleRedirect(redirectDto);

        assertTrue(redirectResponse.isSuccess());
        GoogleRedirectResponseDto data = redirectResponse.getData();
        assertNotNull(data);
        assertEquals(responseId, data.responseId());
        assertNotNull(data.redirectClickedAt());
        assertNotNull(data.reviewPlatformId());
        assertEquals("Google Maps", data.platformName());
        assertTrue(data.reviewDirectUrl().contains("writereview"));
        assertNotNull(data.placeName());

        // Kiểm tra trong CSDL survey_responses
        Optional<SurveyResponse> saved = surveyResponseRepository.findById(responseId);
        assertTrue(saved.isPresent());
        assertNotNull(saved.get().getRedirectClickedAt());
        assertEquals(data.reviewPlatformId(), saved.get().getReviewPlatformId());
    }

    @Test
    @DisplayName("E1.2: Ghi nhận chuyển tiếp với Response ID null phải ném ngoại lệ")
    void testRecordGoogleRedirectNullIdThrows() {
        assertThrows(IllegalArgumentException.class, () -> {
            surveyController.recordGoogleRedirect(new GoogleRedirectRequestDto(null));
        });
    }

    @Test
    @DisplayName("SCRUM-611: google-redirect với responseId không tồn tại trả 404 SESSION_NOT_FOUND sạch")
    void testRecordGoogleRedirectUnknownResponseReturns404() {
        ApiException ex = assertThrows(ApiException.class, () ->
                surveyController.recordGoogleRedirect(new GoogleRedirectRequestDto(UUID.randomUUID())));

        assertEquals(404, ex.getStatus().value());
        assertEquals("SESSION_NOT_FOUND", ex.getCode());
    }

    @Test
    @DisplayName("SCRUM-611: chi nhánh chưa cấu hình Google Maps thì rate không chứa Place ID giả và redirect trả 400 GOOGLE_MAPS_NOT_CONFIGURED")
    void testGoogleMapsNotConfiguredReturnsCleanErrors() {
        when(supabase.one(any(), eq(ReviewPlatform.class), contains("where branch_id = ?"), eq(BRANCH_ID)))
                .thenReturn(Optional.empty());
        when(supabase.list(any(), eq(ReviewPlatform.class), contains("where branch_id = ?"), eq(BRANCH_ID)))
                .thenReturn(List.of());

        SurveyInitResponseDto init = surveyService.getOrInitSession("MC-B04", "127.0.0.1", "Mobile Chrome");
        RateResultDto rateResult = surveyController.submitRating(new RateRequestDto(init.getSessionId(), 5)).getData();

        assertNull(rateResult.getReviewDirectUrl());
        assertNull(rateResult.getGoogleReviewUrl());

        ApiException ex = assertThrows(ApiException.class, () ->
                surveyController.recordGoogleRedirect(new GoogleRedirectRequestDto(rateResult.getResponseId())));
        assertEquals(400, ex.getStatus().value());
        assertEquals("GOOGLE_MAPS_NOT_CONFIGURED", ex.getCode());
    }

    @Test
    @DisplayName("E1.1: Đánh giá sao không hợp lệ (<1 hoặc >5) phải ném ngoại lệ")
    void testInvalidRating() {
        SurveyInitResponseDto init = surveyService.getOrInitSession("MC-B04", "127.0.0.1", "Mobile Chrome");
        assertThrows(IllegalArgumentException.class, () ->
                surveyService.submitRating(new RateRequestDto(init.getSessionId(), 6)));
        assertThrows(IllegalArgumentException.class, () ->
                surveyService.submitRating(new RateRequestDto(init.getSessionId(), 0)));
    }

    @Test
    @DisplayName("E25.1: POST /api/v1/surveys/{sessionId}/referral trả HTTP 409 khi phiên chưa hoàn thành")
    void testReferralEndpointReturnsConflictWhenSessionIncomplete() throws Exception {
        ReferralService referralService = mock(ReferralService.class);
        UUID sessionId = UUID.randomUUID();
        when(referralService.getOrCreateReferral(sessionId))
                .thenThrow(new IllegalStateException("Phiên khảo sát chưa hoàn thành"));

        MockMvc mockMvc = MockMvcBuilders
                .standaloneSetup(new SurveyController(surveyService, referralService))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();

        mockMvc.perform(post("/api/v1/surveys/{sessionId}/referral", sessionId))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("REFERRAL_PRECONDITION_FAILED"))
                .andExpect(jsonPath("$.message").value("Phiên khảo sát chưa hoàn thành"));
    }
}
