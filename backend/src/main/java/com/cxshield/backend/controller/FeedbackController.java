package com.cxshield.backend.controller;

import com.cxshield.backend.common.ApiResponse;
import com.cxshield.backend.dto.FeedbackRequestDto;
import com.cxshield.backend.dto.FeedbackResponseDto;
import com.cxshield.backend.dto.UrgentCallbackRequestDto;
import com.cxshield.backend.entity.FeedbackTopic;
import com.cxshield.backend.service.FeedbackService;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/feedbacks")
public class FeedbackController {

    private final FeedbackService feedbackService;

    public FeedbackController(FeedbackService feedbackService) {
        this.feedbackService = feedbackService;
    }

    /**
     * E1.3: Gửi form góp ý riêng tư nội bộ (1-3 sao)
     * Lưu vào feedbacks, phát sự kiện cảnh báo E2.2, điều hướng sang M1-06
     */
    @PostMapping
    public ApiResponse<FeedbackResponseDto> submitFeedback(@RequestBody FeedbackRequestDto requestDto) {
        FeedbackResponseDto response = feedbackService.submitFeedback(requestDto);
        return ApiResponse.success("Gửi góp ý thành công", response);
    }

    /**
     * SCRUM-601: Upload file ghi âm góp ý (MediaRecorder blob) lên local Spring Boot backend.
     * Public endpoint (khách chưa đăng nhập), tối đa 10MB, chỉ nhận audio/webm|ogg|mp4|mpeg|wav.
     * Trả về {@code data.voiceRecordUrl} dạng {@code /uploads/voices/{uuid}.{ext}} để gửi kèm
     * khi gọi {@code POST /api/v1/feedbacks}.
     */
    @PostMapping(value = "/voice-upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ApiResponse<Map<String, String>> uploadVoiceRecording(@RequestParam("file") MultipartFile file) {
        String voiceRecordUrl = feedbackService.uploadVoiceRecording(file);
        return ApiResponse.success("Tải file ghi âm thành công", Map.of("voiceRecordUrl", voiceRecordUrl));
    }

    @PostMapping("/urgent-callback")
    public ApiResponse<FeedbackResponseDto> requestUrgentCallback(@RequestBody UrgentCallbackRequestDto request) {
        FeedbackResponseDto response = feedbackService.requestUrgentCallback(request.responseId(), request.customerPhone());
        return ApiResponse.success("Đã gửi yêu cầu gọi lại", response);
    }

    /**
     * Lấy danh sách các chủ đề góp ý phục vụ gợi ý trên form
     */
    @GetMapping("/topics")
    public ApiResponse<List<FeedbackTopic>> getTopics(
            @RequestParam(value = "sessionId", required = false) java.util.UUID sessionId) {
        List<FeedbackTopic> topics = sessionId == null
                ? feedbackService.getActiveTopics()
                : feedbackService.getActiveTopics(sessionId);
        return ApiResponse.success(topics);
    }
}

