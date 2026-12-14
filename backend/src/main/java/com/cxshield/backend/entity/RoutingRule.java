package com.cxshield.backend.entity;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.time.Instant;
import java.util.UUID;

@JsonIgnoreProperties(ignoreUnknown = true)
@JsonInclude(JsonInclude.Include.NON_NULL)
public class RoutingRule {
    @JsonProperty("id")
    private UUID id;

    @JsonProperty("business_id")
    private UUID businessId;

    @JsonProperty("satisfied_min_score")
    private int satisfiedMinScore;

    @JsonProperty("satisfied_max_score")
    private int satisfiedMaxScore;

    @JsonProperty("public_review_enabled")
    private boolean publicReviewEnabled;

    @JsonProperty("created_at")
    private Instant createdAt;

    @JsonProperty("updated_at")
    private Instant updatedAt;

    public RoutingRule() {
        this.id = UUID.randomUUID();
        this.satisfiedMinScore = 4;
        this.satisfiedMaxScore = 5;
        this.publicReviewEnabled = true;
        this.createdAt = Instant.now();
        this.updatedAt = Instant.now();
    }

    public RoutingRule(UUID businessId, int satisfiedMinScore, int satisfiedMaxScore, boolean publicReviewEnabled) {
        this.id = UUID.randomUUID();
        this.businessId = businessId;
        this.satisfiedMinScore = satisfiedMinScore;
        this.satisfiedMaxScore = satisfiedMaxScore;
        this.publicReviewEnabled = publicReviewEnabled;
        this.createdAt = Instant.now();
        this.updatedAt = Instant.now();
    }

    public RoutingRule(UUID id, UUID businessId, int satisfiedMinScore, int satisfiedMaxScore, boolean publicReviewEnabled) {
        this.id = id != null ? id : UUID.randomUUID();
        this.businessId = businessId;
        this.satisfiedMinScore = satisfiedMinScore;
        this.satisfiedMaxScore = satisfiedMaxScore;
        this.publicReviewEnabled = publicReviewEnabled;
        this.createdAt = Instant.now();
        this.updatedAt = Instant.now();
    }

    public boolean isSatisfied(int rating) {
        return rating >= satisfiedMinScore && rating <= satisfiedMaxScore;
    }

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }

    public UUID getBusinessId() { return businessId; }
    public void setBusinessId(UUID businessId) { this.businessId = businessId; }

    @JsonProperty("satisfied_min_score")
    public int getSatisfiedMinScore() { return satisfiedMinScore; }
    @JsonProperty("satisfied_min_score")
    public void setSatisfiedMinScore(int satisfiedMinScore) { this.satisfiedMinScore = satisfiedMinScore; }

    @JsonProperty("satisfied_max_score")
    public int getSatisfiedMaxScore() { return satisfiedMaxScore; }
    @JsonProperty("satisfied_max_score")
    public void setSatisfiedMaxScore(int satisfiedMaxScore) { this.satisfiedMaxScore = satisfiedMaxScore; }

    @JsonProperty("public_review_enabled")
    public boolean isPublicReviewEnabled() { return publicReviewEnabled; }
    @JsonProperty("public_review_enabled")
    public void setPublicReviewEnabled(boolean publicReviewEnabled) { this.publicReviewEnabled = publicReviewEnabled; }

    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }

    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}