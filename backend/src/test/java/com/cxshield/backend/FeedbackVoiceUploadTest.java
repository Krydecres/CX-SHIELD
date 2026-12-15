package com.cxshield.backend;

import com.cxshield.backend.common.ApiResponse;
import com.cxshield.backend.common.GlobalExceptionHandler;
import com.cxshield.backend.controller.FeedbackController;
import com.cxshield.backend.dto.FeedbackRequestDto;
import com.cxshield.backend.entity.Feedback;
import com.cxshield.backend.entity.SurveyResponse;
import com.cxshield.backend.entity.SurveySession;
import com.cxshield.backend.repository.FeedbackRepository;
import com.cxshield.backend.repository.FeedbackTopicLinkRepository;
import com.cxshield.backend.repository.FeedbackTopicRepository;
import com.cxshield.backend.repository.SurveyResponseRepository;
import com.cxshield.backend.repository.SurveySessionRepository;
import com.cxshield.backend.service.RecaptchaService;
import com.cxshield.backend.service.impl.FeedbackServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * SCRUM-601/604: Upload file ghi âm lên local Spring Boot backend qua
 * {@code POST /api/v1/feedbacks/voice-upload} (không Supabase Storage, không external AI/STT)
 * và lưu voiceRecordUrl/transcriptText/sttStatus khi submit feedback.
 */
class FeedbackVoiceUploadTest {

    private static final UUID BUSINESS_ID = UUID.fromString("a0eebc99-9c0b-4ef8-bb6d-6bb9bd380a11");
    private static final UUID BRANCH_ID = UUID.fromString("b0eebc99-9c0b-4ef8-bb6d-6bb9bd380a22");

    @TempDir
    Path tempDir;

    private FeedbackServiceImpl service;
    private FeedbackController controller;
    private FeedbackRepository feedbackRepository;
    private SurveyResponseRepository surveyResponseRepository;
    private SurveySessionRepository surveySessionRepository;

    private UUID responseId;
    private UUID sessionId;

    @BeforeEach
    void setUp() {
        feedbackRepository = mock(FeedbackRepository.class);
        FeedbackTopicRepository feedbackTopicRepository = mock(FeedbackTopicRepository.class);
        FeedbackTopicLinkRepository feedbackTopicLinkRepository = mock(FeedbackTopicLinkRepository.class);
        surveyResponseRepository = mock(SurveyResponseRepository.class);
        surveySessionRepository = mock(SurveySessionRepository.class);
        ApplicationEventPublisher eventPublisher = mock(ApplicationEventPublisher.class);
        RecaptchaService recaptchaService = mock(RecaptchaService.class);
        when(recaptchaService.verify(any(), any())).thenReturn(Optional.empty());

        service = new FeedbackServiceImpl(
                feedbackRepository,
                feedbackTopicRepository,
                feedbackTopicLinkRepository,
                surveyResponseRepository,
                surveySessionRepository,
                eventPublisher,
                recaptchaService
        );
        service.setVoiceUploadDir(tempDir.toString());
        controller = new FeedbackController(service);

        sessionId = UUID.randomUUID();
        responseId = UUID.randomUUID();

        SurveySession session = new SurveySession();
        session.setId(sessionId);
        session.setBusinessId(BUSINESS_ID);
        session.setBranchId(BRANCH_ID);
        when(surveySessionRepository.findById(sessionId)).thenReturn(Optional.of(session));

        SurveyResponse response = new SurveyResponse();
        response.setId(responseId);
        response.setBusinessId(BUSINESS_ID);
        response.setSessionId(sessionId);
        response.setStarRating(2);
        response.setSentimentGroup("UNSATISFIED");
        when(surveyResponseRepository.findById(responseId)).thenReturn(Optional.of(response));

        when(feedbackRepository.findByResponseId(any())).thenReturn(Optional.empty());
        when(feedbackRepository.save(any(Feedback.class))).thenAnswer(invocation -> {
            Feedback feedback = invocation.getArgument(0);
            if (feedback.getId() == null) {
                feedback.setId(UUID.randomUUID());
            }
            return feedback;
        });
    }

    private Feedback captureSavedFeedback(FeedbackRequestDto dto) {
        controller.submitFeedback(dto);
        ArgumentCaptor<Feedback> captor = ArgumentCaptor.forClass(Feedback.class);
        org.mockito.Mockito.verify(feedbackRepository, org.mockito.Mockito.atLeastOnce()).save(captor.capture());
        java.util.List<Feedback> saved = captor.getAllValues();
        return saved.get(saved.size() - 1);
    }

    @Test
    @DisplayName("SCRUM-601: Upload audio/webm lưu file local ./uploads/voices/{uuid}.webm và trả voiceRecordUrl tương đối")
    void uploadWebmSavesLocalFileAndReturnsRelativeUrl() throws Exception {
        byte[] audio = "fake-webm-audio".getBytes(StandardCharsets.UTF_8);
        MockMultipartFile file = new MockMultipartFile("file", "voice.webm", "audio/webm", audio);

        ApiResponse<Map<String, String>> response = controller.uploadVoiceRecording(file);

        assertTrue(response.isSuccess());
        String url = response.getData().get("voiceRecordUrl");
        assertNotNull(url);
        assertTrue(url.startsWith("/uploads/voices/"));
        assertTrue(url.endsWith(".webm"));

        String fileName = url.substring("/uploads/voices/".length());
        assertDoesNotThrow(() -> UUID.fromString(fileName.substring(0, fileName.length() - ".webm".length())));
        Path saved = tempDir.resolve(fileName);
        assertTrue(Files.exists(saved));
        assertArrayEquals(audio, Files.readAllBytes(saved));
    }

    @Test
    @DisplayName("SCRUM-601: Upload audio/ogg;codecs=opus (Chrome) được chuẩn hóa và lưu đuôi .ogg")
    void uploadOggWithCodecsParameterIsAccepted() {
        MockMultipartFile file = new MockMultipartFile(
                "file", "voice.ogg", "audio/ogg;codecs=opus", "ogg-bytes".getBytes(StandardCharsets.UTF_8));

        String url = service.uploadVoiceRecording(file);

        assertTrue(url.endsWith(".ogg"));
        assertTrue(Files.exists(tempDir.resolve(url.substring("/uploads/voices/".length()))));
    }

    @Test
    @DisplayName("SCRUM-601: Từ chối MIME không phải audio và file trống")
    void uploadRejectsUnsupportedMimeAndEmptyFile() {
        MockMultipartFile textFile = new MockMultipartFile(
                "file", "note.txt", "text/plain", "hello".getBytes(StandardCharsets.UTF_8));
        assertThrows(IllegalArgumentException.class, () -> service.uploadVoiceRecording(textFile));

        MockMultipartFile emptyFile = new MockMultipartFile(
                "file", "voice.webm", "audio/webm", new byte[0]);
        assertThrows(IllegalArgumentException.class, () -> service.uploadVoiceRecording(emptyFile));

        assertThrows(IllegalArgumentException.class, () -> service.uploadVoiceRecording(null));
    }

    @Test
    @DisplayName("SCRUM-601: Từ chối file ghi âm vượt quá 10MB")
    void uploadRejectsFileOver10Mb() {
        byte[] tooBig = new byte[(int) (10L * 1024 * 1024) + 1];
        MockMultipartFile file = new MockMultipartFile("file", "voice.webm", "audio/webm", tooBig);

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> service.uploadVoiceRecording(file));
        assertTrue(ex.getMessage().contains("10MB"));
    }

    @Test
    @DisplayName("SCRUM-601: Endpoint voice-upload trả HTTP 200 với $.data.voiceRecordUrl; MIME sai trả 400")
    void voiceUploadEndpointReturns200And400() throws Exception {
        MockMvc mockMvc = MockMvcBuilders.standaloneSetup(controller)
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();

        MockMultipartFile ok = new MockMultipartFile(
                "file", "voice.webm", "audio/webm", "webm".getBytes(StandardCharsets.UTF_8));
        mockMvc.perform(multipart("/api/v1/feedbacks/voice-upload").file(ok))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.voiceRecordUrl").exists())
                .andExpect(jsonPath("$.data.voiceRecordUrl").value(org.hamcrest.Matchers.startsWith("/uploads/voices/")));

        MockMultipartFile bad = new MockMultipartFile(
                "file", "evil.exe", "application/x-msdownload", "x".getBytes(StandardCharsets.UTF_8));
        mockMvc.perform(multipart("/api/v1/feedbacks/voice-upload").file(bad))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("SCRUM-604: Submit feedback lưu voiceRecordUrl + transcriptText và sttStatus=COMPLETED khi có transcript")
    void submitFeedbackSavesVoiceFieldsWithCompletedStatus() {
        FeedbackRequestDto dto = new FeedbackRequestDto(
                responseId, "Món ăn phục vụ hơi chậm.", null, false);
        dto.setVoiceRecordUrl("/uploads/voices/abc.webm");
        dto.setTranscriptText("Món ăn phục vụ hơi chậm");
        dto.setVoiceDurationSeconds(7);

        Feedback saved = captureSavedFeedback(dto);

        assertEquals("/uploads/voices/abc.webm", saved.getVoiceRecordUrl());
        assertEquals("/uploads/voices/abc.webm", saved.getAudioUrl());
        assertEquals("Món ăn phục vụ hơi chậm", saved.getTranscriptText());
        assertEquals("COMPLETED", saved.getSttStatus());
        assertEquals(7, saved.getVoiceDurationSeconds());
    }

    @Test
    @DisplayName("SCRUM-604: Chỉ có audio không transcript -> sttStatus FAILED; client gửi SKIPPED thì giữ nguyên")
    void submitFeedbackAudioOnlyDerivesFailedOrKeepsSkipped() {
        FeedbackRequestDto audioOnly = new FeedbackRequestDto(
                responseId, "Khách gửi góp ý bằng giọng nói.", null, false);
        audioOnly.setVoiceRecordUrl("/uploads/voices/only-audio.ogg");
        Feedback savedAudioOnly = captureSavedFeedback(audioOnly);
        assertEquals("FAILED", savedAudioOnly.getSttStatus());
        assertNull(savedAudioOnly.getTranscriptText());

        FeedbackRequestDto skipped = new FeedbackRequestDto(
                responseId, "Khách gửi góp ý bằng giọng nói.", null, false);
        skipped.setVoiceRecordUrl("/uploads/voices/only-audio.ogg");
        skipped.setSttStatus("SKIPPED");
        Feedback savedSkipped = captureSavedFeedback(skipped);
        assertEquals("SKIPPED", savedSkipped.getSttStatus());
    }

    @Test
    @DisplayName("SCRUM-604: Không audio không transcript -> sttStatus NONE như cũ")
    void submitFeedbackWithoutVoiceKeepsNoneStatus() {
        FeedbackRequestDto dto = new FeedbackRequestDto(
                responseId, "Không gian hơi ồn.", null, false);

        Feedback saved = captureSavedFeedback(dto);

        assertNull(saved.getVoiceRecordUrl());
        assertEquals("NONE", saved.getSttStatus());
    }
}
