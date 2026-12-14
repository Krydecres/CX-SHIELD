package com.cxshield.backend.entity;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@JsonIgnoreProperties(ignoreUnknown = true)
@JsonInclude(JsonInclude.Include.NON_NULL)
public class FeedbackTopicLink {
    @JsonProperty("id")
    private UUID id;

    @JsonProperty("feedback_id")
    private UUID feedbackId;

    @JsonProperty("complaint_id")
    private UUID complaintId;

    @JsonProperty("topic_id")
    private UUID topicId;

    @JsonProperty("source")
    private String source;

    @JsonProperty("confidence")
    private BigDecimal confidence;

    @JsonProperty("edited_manually")
    private boolean editedManually;

    @JsonProperty("created_at")
    private Instant createdAt;

    @JsonProperty("updated_at")
    private Instant updatedAt;

    public FeedbackTopicLink() {
        this.id = UUID.randomUUID();
        this.source = "CUSTOMER_SELECT";
        this.confidence = BigDecimal.ONE;
        this.editedManually = false;
        this.createdAt = Instant.now();
        this.updatedAt = Instant.now();
    }

    public FeedbackTopicLink(UUID id, UUID feedbackId, UUID complaintId, UUID topicId, String source, BigDecimal confidence, boolean editedManually, Instant createdAt) {
        this.id = id;
        this.feedbackId = feedbackId;
        this.complaintId = complaintId;
        this.topicId = topicId;
        this.source = source != null ? source : "CUSTOMER_SELECT";
        this.confidence = confidence != null ? confidence : BigDecimal.ONE;
        this.editedManually = editedManually;
        this.createdAt = createdAt != null ? createdAt : Instant.now();
        this.updatedAt = Instant.now();
    }

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }
    public UUID getFeedbackId() { return feedbackId; }
    public void setFeedbackId(UUID feedbackId) { this.feedbackId = feedbackId; }
    public UUID getComplaintId() { return complaintId; }
    public void setComplaintId(UUID complaintId) { this.complaintId = complaintId; }
    public UUID getTopicId() { return topicId; }
    public void setTopicId(UUID topicId) { this.topicId = topicId; }
    public String getSource() { return source; }
    public void setSource(String source) { this.source = source; }
    public BigDecimal getConfidence() { return confidence; }
    public void setConfidence(BigDecimal confidence) { this.confidence = confidence; }
    @JsonProperty("edited_manually")
    public boolean isEditedManually() { return editedManually; }
    @JsonProperty("edited_manually")
    public void setEditedManually(boolean editedManually) { this.editedManually = editedManually; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}