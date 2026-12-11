package com.cxshield.backend.entity;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.time.Instant;
import java.util.UUID;

@JsonIgnoreProperties(ignoreUnknown = true)
@JsonInclude(JsonInclude.Include.NON_NULL)
public class Feedback {
    @JsonProperty("id")
    private UUID id;

    @JsonProperty("business_id")
    private UUID businessId;

    @JsonProperty("branch_id")
    private UUID branchId;

    @JsonProperty("response_id")
    private UUID responseId;

    @JsonProperty("customer_id")
    private UUID customerId;

    @JsonProperty("comment_text")
    private String commentText;

    @JsonProperty("customer_phone")
    private String customerPhone;

    @JsonProperty("contact_purpose")
    private String contactPurpose;

    @JsonProperty("consent_at")
    private Instant consentAt;

    @JsonProperty("voice_record_url")
    private String voiceRecordUrl;

    @JsonProperty("voice_duration_seconds")
    private Integer voiceDurationSeconds;

    @JsonProperty("transcript_text")
    private String transcriptText;

    @JsonProperty("stt_status")
    private String sttStatus;

    @JsonProperty("is_urgent_callback")
    private boolean isUrgentCallback;

    @JsonProperty("urgency_level")
    private int urgencyLevel;

    @JsonProperty("status")
    private String status;

    @JsonProperty("submitted_at")
    private Instant submittedAt;

    @JsonProperty("created_at")
    private Instant createdAt;

    @JsonProperty("updated_at")
    private Instant updatedAt;

    @JsonProperty("establishment_id")
    private UUID establishmentId;

    @JsonProperty("source")
    private String source;

    @JsonProperty("rating")
    private Integer rating;

    @JsonProperty("content_text")
    private String contentText;

    @JsonProperty("audio_url")
    private String audioUrl;

    @JsonProperty("audio_transcript")
    private String audioTranscript;

    @JsonProperty("table_location")
    private String tableLocation;

    @JsonProperty("google_review_id")
    private String googleReviewId;

    @JsonProperty("is_replied")
    private boolean isReplied;

    public Feedback() {
        this.id = UUID.randomUUID();
        this.status = "NEW";
        this.sttStatus = "NONE";
        this.urgencyLevel = 1;
        this.isUrgentCallback = false;
        this.isReplied = false;
        this.submittedAt = Instant.now();
        this.createdAt = Instant.now();
        this.updatedAt = Instant.now();
    }

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }
    public UUID getBusinessId() { return businessId; }
    public void setBusinessId(UUID businessId) { this.businessId = businessId; }
    public UUID getBranchId() { return branchId; }
    public void setBranchId(UUID branchId) { this.branchId = branchId; }
    public UUID getResponseId() { return responseId; }
    public void setResponseId(UUID responseId) { this.responseId = responseId; }
    public UUID getCustomerId() { return customerId; }
    public void setCustomerId(UUID customerId) { this.customerId = customerId; }
    public String getCommentText() { return commentText; }
    public void setCommentText(String commentText) { this.commentText = commentText; }
    public String getCustomerPhone() { return customerPhone; }
    public void setCustomerPhone(String customerPhone) { this.customerPhone = customerPhone; }
    public String getContactPurpose() { return contactPurpose; }
    public void setContactPurpose(String contactPurpose) { this.contactPurpose = contactPurpose; }
    public Instant getConsentAt() { return consentAt; }
    public void setConsentAt(Instant consentAt) { this.consentAt = consentAt; }
    public String getVoiceRecordUrl() { return voiceRecordUrl; }
    public void setVoiceRecordUrl(String voiceRecordUrl) { this.voiceRecordUrl = voiceRecordUrl; }
    public Integer getVoiceDurationSeconds() { return voiceDurationSeconds; }
    public void setVoiceDurationSeconds(Integer voiceDurationSeconds) { this.voiceDurationSeconds = voiceDurationSeconds; }
    public String getTranscriptText() { return transcriptText; }
    public void setTranscriptText(String transcriptText) { this.transcriptText = transcriptText; }
    public String getSttStatus() { return sttStatus; }
    public void setSttStatus(String sttStatus) { this.sttStatus = sttStatus; }
    @JsonProperty("is_urgent_callback")
    public boolean isUrgentCallback() { return isUrgentCallback; }
    @JsonProperty("is_urgent_callback")
    public void setUrgentCallback(boolean urgentCallback) { isUrgentCallback = urgentCallback; }
    public int getUrgencyLevel() { return urgencyLevel; }
    public void setUrgencyLevel(int urgencyLevel) { this.urgencyLevel = urgencyLevel; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public Instant getSubmittedAt() { return submittedAt; }
    public void setSubmittedAt(Instant submittedAt) { this.submittedAt = submittedAt; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
    public UUID getEstablishmentId() { return establishmentId; }
    public void setEstablishmentId(UUID establishmentId) { this.establishmentId = establishmentId; }
    public String getSource() { return source; }
    public void setSource(String source) { this.source = source; }
    public Integer getRating() { return rating; }
    public void setRating(Integer rating) { this.rating = rating; }
    public String getContentText() { return contentText; }
    public void setContentText(String contentText) { this.contentText = contentText; }
    public String getAudioUrl() { return audioUrl; }
    public void setAudioUrl(String audioUrl) { this.audioUrl = audioUrl; }
    public String getAudioTranscript() { return audioTranscript; }
    public void setAudioTranscript(String audioTranscript) { this.audioTranscript = audioTranscript; }
    public String getTableLocation() { return tableLocation; }
    public void setTableLocation(String tableLocation) { this.tableLocation = tableLocation; }
    public String getGoogleReviewId() { return googleReviewId; }
    public void setGoogleReviewId(String googleReviewId) { this.googleReviewId = googleReviewId; }
    @JsonProperty("is_replied")
    public boolean isReplied() { return isReplied; }
    @JsonProperty("is_replied")
    public void setReplied(boolean replied) { isReplied = replied; }
}