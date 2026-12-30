package com.cxshield.backend.service;

import com.cxshield.backend.dto.FeedbackRequestDto;
import com.cxshield.backend.dto.FeedbackResponseDto;
import com.cxshield.backend.entity.FeedbackTopic;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.UUID;

public interface FeedbackService {
    /**
     * Tiếp nhận góp ý nội bộ từ khách (1-3 sao)
     * Lưu vào feedbacks, phát sự kiện cảnh báo E2.2, chuyển sang M1-06
     */
    FeedbackResponseDto submitFeedback(FeedbackRequestDto dto);

    FeedbackResponseDto requestUrgentCallback(java.util.UUID responseId, String customerPhone);

    /**
     * SCRUM-601: Lưu file ghi âm góp ý vào thư mục local của Spring Boot backend
     * (không dùng Supabase Storage / external AI), trả về URL tương đối
     * {@code /uploads/voices/{uuid}.{ext}} để lưu vào {@code public.feedbacks.voice_record_url}.
     */
    String uploadVoiceRecording(MultipartFile file);

    /**
     * Lấy danh sách các chủ đề góp ý đang hoạt động
     */
    List<FeedbackTopic> getActiveTopics();

    /** Chủ đề của cơ sở ứng với phiên khảo sát. */
    default List<FeedbackTopic> getActiveTopics(UUID sessionId) {
        return getActiveTopics();
    }
}

