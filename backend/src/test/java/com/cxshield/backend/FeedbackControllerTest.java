package com.cxshield.backend;

import com.cxshield.backend.common.ApiResponse;
import com.cxshield.backend.controller.FeedbackController;
import com.cxshield.backend.dto.FeedbackRequestDto;
import com.cxshield.backend.dto.FeedbackResponseDto;
import com.cxshield.backend.entity.Feedback;
import com.cxshield.backend.entity.FeedbackTopic;
import com.cxshield.backend.entity.FeedbackTopicLink;
import com.cxshield.backend.entity.SurveyResponse;
import com.cxshield.backend.entity.SurveySession;
import com.cxshield.backend.event.FeedbackCreatedEvent;
import com.cxshield.backend.repository.FeedbackRepository;
import com.cxshield.backend.repository.FeedbackTopicLinkRepository;
import com.cxshield.backend.repository.FeedbackTopicRepository;
import com.cxshield.backend.repository.SurveyResponseRepository;
import com.cxshield.backend.repository.SurveySessionRepository;
import com.cxshield.backend.service.FeedbackService;
import com.cxshield.backend.service.RecaptchaService;
import com.cxshield.backend.service.impl.FeedbackServiceImpl;
import com.cxshield.backend.db.Db;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationEventPublisher;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class FeedbackControllerTest {

    private static final UUID BUSINESS_ID = UUID.fromString("a0eebc99-9c0b-4ef8-bb6d-6bb9bd380a11");
    private static final UUID BRANCH_ID = UUID.fromString("b0eebc99-9c0b-4ef8-bb6d-6bb9bd380a22");

    private Db supabase;
    private FeedbackRepository feedbackRepository;
    private FeedbackTopicLinkRepository feedbackTopicLinkRepository;
    private SurveyResponseRepository surveyResponseRepository;
    private SurveySessionRepository surveySessionRepository;
    private FeedbackService feedbackService;
    private FeedbackController feedbackController;
    private RecaptchaService recaptchaService;
    private ApplicationEventPublisher eventPublisher;

    private UUID testSessionId;
    private UUID testResponseId;
    private final Map<UUID, Feedback> feedbackStore = new ConcurrentHashMap<>();

    @BeforeEach
    void setUp() {
        supabase = mock(Db.class);
        when(supabase.service()).thenReturn(Db.Session.SERVICE);
        // Giữ lại entity gốc trong map cột để kiểm tra dữ liệu được ghi.
        when(supabase.columns(any())).thenAnswer(invocation -> Map.of("__entity", invocation.getArgument(0)));
        eventPublisher = mock(ApplicationEventPublisher.class);
        feedbackTopicLinkRepository = new FeedbackTopicLinkRepository();
        feedbackStore.clear();

        // 1. Tạo phiên khảo sát có business_id và branch_id
        SurveySession session = new SurveySession();
        testSessionId = session.getId();
        session.setBusinessId(BUSINESS_ID);
        session.setBranchId(BRANCH_ID);
        session.setTableOrAreaCode("Bàn 04");

        when(supabase.one(any(), eq(SurveySession.class), anyString(), eq(testSessionId)))
                .thenReturn(Optional.of(session));

        // 2. Tạo kết quả đánh giá 2 sao có business_id và sentiment_group UNSATISFIED
        SurveyResponse response = new SurveyResponse();
        testResponseId = response.getId();
        response.setBusinessId(BUSINESS_ID);
        response.setSessionId(testSessionId);
        response.setStarRating(2);
        response.setSentimentGroup("UNSATISFIED");

        when(supabase.one(any(), eq(SurveyResponse.class), anyString(), eq(testResponseId)))
                .thenReturn(Optional.of(response));

        // 3. Mock lưu feedback vào CSDL
        doAnswer(invocation -> {
            Map<String, Object> columns = invocation.getArgument(3);
            Feedback f = (Feedback) columns.get("__entity");
            feedbackStore.put(f.getId(), f);
            return 1;
        }).when(supabase).upsert(any(), eq("feedbacks"), eq("id"), anyMap());

        when(supabase.one(any(), eq(Feedback.class), anyString(), any())).thenAnswer(invocation -> {
            String sql = invocation.getArgument(2);
            UUID id = (UUID) invocation.getArgument(3);
            if (sql.contains("where id = ?")) {
                return Optional.ofNullable(feedbackStore.get(id));
            }
            if (sql.contains("where response_id = ?")) {
                return feedbackStore.values().stream().filter(f -> id.equals(f.getResponseId())).findFirst();
            }
            return Optional.empty();
        });

        feedbackRepository = new FeedbackRepository(supabase);
        FeedbackTopicRepository feedbackTopicRepository = new FeedbackTopicRepository();
        surveyResponseRepository = new SurveyResponseRepository(supabase);
        surveySessionRepository = new SurveySessionRepository(supabase);

        recaptchaService = mock(RecaptchaService.class);
        when(recaptchaService.verify(any(), any())).thenReturn(Optional.empty());

        feedbackService = new FeedbackServiceImpl(
                feedbackRepository,
                feedbackTopicRepository,
                feedbackTopicLinkRepository,
                surveyResponseRepository,
                surveySessionRepository,
                eventPublisher,
                recaptchaService
        );
        feedbackController = new FeedbackController(feedbackService);
    }

    @Test
    @DisplayName("E1.3: Gửi góp ý hợp lệ có SĐT và đồng ý liên hệ -> Lưu CSDL với business_id, phát event cảnh báo chi nhánh thật, chuyển M1-06")
    void testSubmitValidFeedbackWithPhone() {
        FeedbackRequestDto dto = new FeedbackRequestDto(
                testResponseId,
                "Nhân viên phục vụ nước uống hơi lâu, cần khắc phục.",
                "0901234567",
                true
        );

        ApiResponse<FeedbackResponseDto> response = feedbackController.submitFeedback(dto);

        assertTrue(response.isSuccess());
        FeedbackResponseDto data = response.getData();
        assertNotNull(data);
        assertNotNull(data.getFeedbackId());
        assertEquals("M1-06", data.getTargetScreen());

        // Kiểm tra đã lưu vào bảng feedbacks trong CSDL kèm business_id & branch_id
        Optional<Feedback> saved = feedbackRepository.findById(data.getFeedbackId());
        assertTrue(saved.isPresent());
        assertEquals(BUSINESS_ID, saved.get().getBusinessId());
        assertEquals(BRANCH_ID, saved.get().getBranchId());
        assertEquals("Nhân viên phục vụ nước uống hơi lâu, cần khắc phục.", saved.get().getCommentText());
        assertEquals("0901234567", saved.get().getCustomerPhone());
        assertNotNull(saved.get().getConsentAt());

        // Kiểm tra phát sự kiện FeedbackCreatedEvent có branchId thật
        ArgumentCaptor<FeedbackCreatedEvent> captor = ArgumentCaptor.forClass(FeedbackCreatedEvent.class);
        verify(eventPublisher).publishEvent(captor.capture());
        FeedbackCreatedEvent event = captor.getValue();
        assertEquals(BRANCH_ID, event.getBranchId());
        assertEquals(2, event.getStarRating());
        assertTrue(event.isHasPhone());
    }

    @Test
    @DisplayName("E1.3: Gửi góp ý hợp lệ không có SĐT (không bắt buộc) -> Thành công, chuyển M1-06")
    void testSubmitValidFeedbackWithoutPhone() {
        FeedbackRequestDto dto = new FeedbackRequestDto(
                testResponseId,
                "Không gian hơi ồn ào vào giờ trưa.",
                null,
                false
        );

        ApiResponse<FeedbackResponseDto> response = feedbackController.submitFeedback(dto);

        assertTrue(response.isSuccess());
        assertEquals("M1-06", response.getData().getTargetScreen());

        Optional<Feedback> saved = feedbackRepository.findById(response.getData().getFeedbackId());
        assertTrue(saved.isPresent());
        assertEquals(BUSINESS_ID, saved.get().getBusinessId());
        assertNull(saved.get().getCustomerPhone());
        assertNull(saved.get().getConsentAt());
    }

    @Test
    @DisplayName("E1.3: SĐT sai định dạng Việt Nam -> Báo lỗi")
    void testInvalidVietnamesePhone() {
        FeedbackRequestDto dto = new FeedbackRequestDto(
                testResponseId,
                "Món ăn nguội.",
                "0123456", // Không hợp lệ
                true
        );

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class, () ->
                feedbackController.submitFeedback(dto));
        assertTrue(ex.getMessage().contains("Số điện thoại không đúng định dạng"));
    }

    @Test
    @DisplayName("E1.3: Nội dung góp ý để trống -> Báo lỗi bắt buộc")
    void testEmptyCommentText() {
        FeedbackRequestDto dto = new FeedbackRequestDto(
                testResponseId,
                "   ",
                "0901234567",
                true
        );

        assertThrows(IllegalArgumentException.class, () ->
                feedbackController.submitFeedback(dto));
    }

    @Test
    @DisplayName("E1.3: Nội dung vượt quá 1000 ký tự -> Báo lỗi giới hạn")
    void testCommentTextTooLong() {
        String longComment = "a".repeat(1005);
        FeedbackRequestDto dto = new FeedbackRequestDto(
                testResponseId,
                longComment,
                "0901234567",
                true
        );

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class, () ->
                feedbackController.submitFeedback(dto));
        assertTrue(ex.getMessage().contains("1000 ký tự"));
    }

    @Test
    @DisplayName("E1.3: Lấy danh sách chủ đề góp ý (topics)")
    void testGetTopics() {
        ApiResponse<List<FeedbackTopic>> response = feedbackController.getTopics(null);
        assertTrue(response.isSuccess());
        assertNotNull(response.getData());
        assertFalse(response.getData().isEmpty());
    }

    @Test
    @DisplayName("E1.3: Gửi góp ý kèm chủ đề liên kết (feedback_topic_links)")
    void testSubmitFeedbackWithTopicLinks() {
        UUID topic1 = UUID.fromString("e1eebc99-9c0b-4ef8-bb6d-6bb9bd380001");
        UUID topic2 = UUID.fromString("e1eebc99-9c0b-4ef8-bb6d-6bb9bd380002");

        FeedbackRequestDto dto = new FeedbackRequestDto(
                testResponseId,
                "Món ăn nguội và nhân viên chưa nhiệt tình",
                "0901234567",
                true
        );
        dto.setTopicIds(List.of(topic1, topic2));

        ApiResponse<FeedbackResponseDto> response = feedbackController.submitFeedback(dto);
        assertTrue(response.isSuccess());

        FeedbackResponseDto data = response.getData();
        assertNotNull(data);
        assertEquals(2, data.getTopicIds().size());
        assertTrue(data.getTopicNames().contains("Món ăn / Đồ uống"));
        assertTrue(data.getTopicNames().contains("Thái độ phục vụ"));

        Feedback saved = feedbackRepository.findById(data.getFeedbackId()).orElseThrow();
        assertEquals("NONE", saved.getSttStatus());

        // Kiểm tra lưu vào repository liên kết chủ đề
        List<FeedbackTopicLink> links = feedbackTopicLinkRepository.findByFeedbackId(data.getFeedbackId());
        assertEquals(2, links.size());
        assertEquals("CUSTOMER_SELECT", links.get(0).getSource());
    }

    @Test
    @DisplayName("E20.2: Lưu bản chuyển giọng nói thành chữ cùng feedback")
    void testSubmitFeedbackWithTranscript() {
        FeedbackRequestDto dto = new FeedbackRequestDto(
                testResponseId,
                "Món ăn phục vụ hơi chậm.",
                null,
                false
        );
        dto.setTranscriptText("Món ăn phục vụ hơi chậm.");

        ApiResponse<FeedbackResponseDto> response = feedbackController.submitFeedback(dto);

        Feedback saved = feedbackRepository.findById(response.getData().getFeedbackId()).orElseThrow();
        assertEquals("Món ăn phục vụ hơi chậm.", saved.getTranscriptText());
        assertEquals("COMPLETED", saved.getSttStatus());
    }

    @Test
    @DisplayName("E26.1: Yêu cầu gọi lại lưu số điện thoại và phát cảnh báo khẩn cấp")
    void testRequestUrgentCallback() {
        ApiResponse<FeedbackResponseDto> response = feedbackController.requestUrgentCallback(
                new com.cxshield.backend.dto.UrgentCallbackRequestDto(testResponseId, "0901234567"));

        Feedback saved = feedbackRepository.findById(response.getData().getFeedbackId()).orElseThrow();
        assertTrue(saved.isUrgentCallback());
        assertEquals("0901234567", saved.getCustomerPhone());
        assertEquals(3, saved.getUrgencyLevel());
        assertNotNull(saved.getConsentAt());
        ArgumentCaptor<FeedbackCreatedEvent> captor = ArgumentCaptor.forClass(FeedbackCreatedEvent.class);
        verify(eventPublisher).publishEvent(captor.capture());
        assertTrue(captor.getValue().isUrgentCallback());
        assertTrue(captor.getValue().isHasPhone());
    }

    @Test
    @DisplayName("E1.3: Nội dung ngắn dưới 3 ký tự -> Báo lỗi")
    void testCommentTooShort() {
        FeedbackRequestDto dto = new FeedbackRequestDto(
                testResponseId,
                "ab",
                "0901234567",
                true
        );

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class, () -> {
            feedbackController.submitFeedback(dto);
        });
        assertTrue(ex.getMessage().contains("tối thiểu 3 ký tự"));
    }

    @Test
    @DisplayName("E19.3: CAPTCHA thất bại -> không lưu Feedback và không phát event")
    void testRecaptchaFailureDoesNotSaveFeedbackOrPublishEvent() {
        when(recaptchaService.verify(any(), any()))
                .thenThrow(new IllegalArgumentException("Xác minh reCAPTCHA không hợp lệ"));

        FeedbackRequestDto dto = new FeedbackRequestDto(
                testResponseId,
                "Dịch vụ chưa tốt lắm",
                "0901234567",
                true
        );
        dto.setRecaptchaToken("invalid-token");

        assertThrows(IllegalArgumentException.class, () -> feedbackController.submitFeedback(dto));
        assertTrue(feedbackStore.isEmpty());
        verify(eventPublisher, never()).publishEvent(any());
    }

    @Test
    @DisplayName("E19.3: CAPTCHA thành công -> cập nhật recaptcha_score vào survey_sessions")
    void testRecaptchaSuccessUpdatesSessionScore() {
        when(recaptchaService.verify("valid-token", RecaptchaService.ACTION_SUBMIT_FEEDBACK))
                .thenReturn(Optional.of(new BigDecimal("0.85")));

        FeedbackRequestDto dto = new FeedbackRequestDto(
                testResponseId,
                "Cần cải thiện tốc độ phục vụ",
                "0901234567",
                true
        );
        dto.setRecaptchaToken("valid-token");

        feedbackController.submitFeedback(dto);

        verify(supabase).upsert(any(), eq("survey_sessions"), eq("id"), argThat(columns ->
                columns.get("__entity") instanceof SurveySession s
                        && new BigDecimal("0.85").equals(s.getRecaptchaScore())
        ));
    }
}
