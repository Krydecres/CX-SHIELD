package com.cxshield.backend.service.impl;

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
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;

@Service
public class FeedbackServiceImpl implements FeedbackService {
    private static final Logger log = LoggerFactory.getLogger(FeedbackServiceImpl.class);

    // Regex kiểm tra số điện thoại Việt Nam (10 số, đầu 03, 05, 07, 08, 09 hoặc +84)
    private static final Pattern VN_PHONE_PATTERN = Pattern.compile("^(0|\\+84)(3|5|7|8|9)[0-9]{8}$");

    private final FeedbackRepository feedbackRepository;
    private final FeedbackTopicRepository feedbackTopicRepository;
    private final FeedbackTopicLinkRepository feedbackTopicLinkRepository;
    private final SurveyResponseRepository surveyResponseRepository;
    private final SurveySessionRepository surveySessionRepository;
    private final ApplicationEventPublisher eventPublisher;
    private final RecaptchaService recaptchaService;

    public FeedbackServiceImpl(FeedbackRepository feedbackRepository,
                               FeedbackTopicRepository feedbackTopicRepository,
                               FeedbackTopicLinkRepository feedbackTopicLinkRepository,
                               SurveyResponseRepository surveyResponseRepository,
                               SurveySessionRepository surveySessionRepository,
                               ApplicationEventPublisher eventPublisher,
                               RecaptchaService recaptchaService) {
        this.feedbackRepository = feedbackRepository;
        this.feedbackTopicRepository = feedbackTopicRepository;
        this.feedbackTopicLinkRepository = feedbackTopicLinkRepository;
        this.surveyResponseRepository = surveyResponseRepository;
        this.surveySessionRepository = surveySessionRepository;
        this.eventPublisher = eventPublisher;
        this.recaptchaService = recaptchaService;
    }

    @Override
    public FeedbackResponseDto submitFeedback(FeedbackRequestDto dto) {
        // 0. Xác minh reCAPTCHA v3 trước khi xử lý góp ý
        Optional<BigDecimal> recaptchaScore = recaptchaService.verify(
                dto.getRecaptchaToken(),
                RecaptchaService.ACTION_SUBMIT_FEEDBACK
        );

        // 1. Kiểm tra responseId
        if (dto.getResponseId() == null) {
            throw new IllegalArgumentException("Mã kết quả đánh giá (responseId) không được để trống");
        }

        // 2. Kiểm tra nội dung góp ý (Bắt buộc, 3 - 1000 ký tự)
        if (dto.getCommentText() == null || dto.getCommentText().trim().isEmpty()) {
            throw new IllegalArgumentException("Nội dung góp ý không được để trống");
        }
        String comment = dto.getCommentText().trim();
        if (comment.length() < 3) {
            throw new IllegalArgumentException("Nội dung góp ý quá ngắn (tối thiểu 3 ký tự)");
        }
        if (comment.length() > 1000) {
            throw new IllegalArgumentException("Nội dung góp ý không được vượt quá 1000 ký tự");
        }

        // 3. Kiểm tra số điện thoại liên hệ (Không bắt buộc, nhưng nếu có phải đúng chuẩn VN)
        String phone = null;
        if (dto.getCustomerPhone() != null && !dto.getCustomerPhone().trim().isEmpty()) {
            String sanitizedPhone = dto.getCustomerPhone().trim().replaceAll("[\\s.-]", "");
            if (!VN_PHONE_PATTERN.matcher(sanitizedPhone).matches()) {
                throw new IllegalArgumentException("Số điện thoại không đúng định dạng Việt Nam (ví dụ: 0901234567 hoặc +84901234567)");
            }
            phone = sanitizedPhone;
        }

        // 4. Lấy thông tin đánh giá gốc từ Supabase để trích xuất businessId, branchId & starRating
        SurveyResponse response = surveyResponseRepository.findById(dto.getResponseId())
                .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy kết quả đánh giá cho responseId: " + dto.getResponseId()));
        int starRating = response.getStarRating();

        SurveySession session = surveySessionRepository.findById(response.getSessionId())
                .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy phiên khảo sát tương ứng"));

        if (recaptchaScore.isPresent()) {
            session.setRecaptchaScore(recaptchaScore.get());
            surveySessionRepository.save(session);
        }

        UUID businessId = session.getBusinessId();
        UUID branchId = session.getBranchId();

        // 5. Khởi tạo và lưu thực thể Feedback vào Supabase (Bắt buộc business_id)
        Feedback feedback = new Feedback();
        feedback.setBusinessId(businessId);
        feedback.setBranchId(branchId);
        feedback.setResponseId(dto.getResponseId());
        feedback.setCommentText(comment);
        feedback.setCustomerPhone(phone);
        feedback.setContactPurpose("CUSTOMER_CARE");
        String transcript = trimmed(dto.getTranscriptText());
        if (transcript != null && transcript.length() > 1000) {
            throw new IllegalArgumentException("Bản ghi chuyển giọng nói thành chữ không được vượt quá 1000 ký tự");
        }
        feedback.setTranscriptText(transcript);
        feedback.setSttStatus(transcript == null ? "NONE" : "COMPLETED");
        if (dto.isConsentToContact() || dto.isUrgentCallback()) {
            feedback.setConsentAt(Instant.now());
        }

        boolean isUrgent = dto.isUrgentCallback() || starRating == 1;
        feedback.setUrgentCallback(isUrgent);
        feedback.setUrgencyLevel(isUrgent ? 3 : 1);
        feedback.setStatus("NEW");

        feedbackRepository.save(feedback);

        // 6. Lưu liên kết chủ đề góp ý (feedback_topic_links)
        List<UUID> savedTopicIds = new ArrayList<>();
        List<String> savedTopicNames = new ArrayList<>();
        if (dto.getTopicIds() != null && !dto.getTopicIds().isEmpty()) {
            for (UUID topicId : dto.getTopicIds()) {
                FeedbackTopicLink link = new FeedbackTopicLink(
                        UUID.randomUUID(),
                        feedback.getId(),
                        null,
                        topicId,
                        "CUSTOMER_SELECT",
                        BigDecimal.ONE,
                        false,
                        Instant.now()
                );
                feedbackTopicLinkRepository.save(link);
                savedTopicIds.add(topicId);
                feedbackTopicRepository.findById(topicId).ifPresent(t -> savedTopicNames.add(t.getName()));
            }
        }

        // Tuân thủ quy ước: KHÔNG ghi SĐT và nội dung ra log, chỉ log ID
        log.info("Đã lưu thành công góp ý nội bộ ID: {} cho Response ID: {}", feedback.getId(), dto.getResponseId());

        // 6. Phát sự kiện để E2.2 gửi cảnh báo (Telegram / Zalo / Email) tới chi nhánh thật
        eventPublisher.publishEvent(new FeedbackCreatedEvent(
                feedback.getId(),
                dto.getResponseId(),
                branchId,
                starRating,
                isUrgent,
                phone != null
        ));

        // 8. Trả về kết quả điều hướng sang màn hình cảm ơn M1-06 kèm danh sách chủ đề đã gắn
        FeedbackResponseDto responseDto = new FeedbackResponseDto(
                feedback.getId(),
                feedback.getResponseId(),
                feedback.getStatus(),
                "M1-06",
                "Góp ý của bạn đã được gửi trực tiếp tới Ban Quản lý. Chúng tôi xin chân thành cảm ơn!",
                feedback.getSubmittedAt()
        );
        responseDto.setTopicIds(savedTopicIds);
        responseDto.setTopicNames(savedTopicNames);
        return responseDto;
    }

    @Override
    public List<FeedbackTopic> getActiveTopics() {
        return feedbackTopicRepository.findAllActive();
    }

    @Override
    public FeedbackResponseDto requestUrgentCallback(UUID responseId, String customerPhone) {
        if (responseId == null) {
            throw new IllegalArgumentException("Mã kết quả đánh giá (responseId) không được để trống");
        }
        String phone = normalizePhone(customerPhone);
        SurveyResponse response = surveyResponseRepository.findById(responseId)
                .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy kết quả đánh giá cho responseId: " + responseId));
        SurveySession session = surveySessionRepository.findById(response.getSessionId())
                .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy phiên khảo sát tương ứng"));

        Feedback feedback = feedbackRepository.findByResponseId(responseId).orElseGet(Feedback::new);
        boolean alreadyRequested = feedback.isUrgentCallback()
                && phone.equals(feedback.getCustomerPhone());
        feedback.setBusinessId(session.getBusinessId());
        feedback.setBranchId(session.getBranchId());
        feedback.setResponseId(responseId);
        feedback.setCustomerPhone(phone);
        feedback.setContactPurpose("CUSTOMER_CARE");
        feedback.setConsentAt(Instant.now());
        feedback.setUrgentCallback(true);
        feedback.setUrgencyLevel(3);
        if (feedback.getStatus() == null || "NEW".equals(feedback.getStatus())) {
            feedback.setStatus("NEW");
        }
        feedbackRepository.save(feedback);

        if (!alreadyRequested) {
            eventPublisher.publishEvent(new FeedbackCreatedEvent(
                    feedback.getId(),
                    responseId,
                    session.getBranchId(),
                    response.getStarRating(),
                    true,
                    true
            ));
        }
        log.info("Đã ghi nhận yêu cầu gọi lại khẩn cấp cho góp ý ID: {}", feedback.getId());
        return new FeedbackResponseDto(
                feedback.getId(),
                responseId,
                feedback.getStatus(),
                "M1-05",
                "Yêu cầu đã được gửi tới quản lý chi nhánh.",
                feedback.getSubmittedAt()
        );
    }

    private static String normalizePhone(String customerPhone) {
        String phone = customerPhone == null ? "" : customerPhone.trim().replaceAll("[\\s.-]", "");
        if (!VN_PHONE_PATTERN.matcher(phone).matches()) {
            throw new IllegalArgumentException("Số điện thoại không đúng định dạng Việt Nam (ví dụ: 0901234567 hoặc +84901234567)");
        }
        return phone;
    }

    private static String trimmed(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
