package com.cxshield.backend.dto;

import com.cxshield.backend.reward.dto.RewardAwardDto;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public class RateResultDto {
    private UUID responseId;
    private UUID sessionId;
    private int starRating;
    private String sentimentGroup; // POSITIVE, NEGATIVE
    private String targetScreen;   // M1-02, M1-04
    private boolean allowUrgentCall; // true if starRating == 1 (for M1-05 option)
    private String message;
    private String hotline;
    private String googleReviewUrl;
    private List<String> suggestedKeywords = new ArrayList<>();
    private boolean publicReviewEnabled = true;
    private String reviewDirectUrl;
    private String placeName;
    private String platformName;
    private UUID reviewPlatformId;
    private RewardAwardDto rewardAward;

    public RateResultDto() {}

    public UUID getResponseId() { return responseId; }
    public void setResponseId(UUID responseId) { this.responseId = responseId; }
    public UUID getSessionId() { return sessionId; }
    public void setSessionId(UUID sessionId) { this.sessionId = sessionId; }
    public int getStarRating() { return starRating; }
    public void setStarRating(int starRating) { this.starRating = starRating; }
    public String getSentimentGroup() { return sentimentGroup; }
    public void setSentimentGroup(String sentimentGroup) { this.sentimentGroup = sentimentGroup; }
    public String getTargetScreen() { return targetScreen; }
    public void setTargetScreen(String targetScreen) { this.targetScreen = targetScreen; }
    public boolean isAllowUrgentCall() { return allowUrgentCall; }
    public void setAllowUrgentCall(boolean allowUrgentCall) { this.allowUrgentCall = allowUrgentCall; }
    public String getMessage() { return message; }
    public void setMessage(String message) { this.message = message; }
    public String getHotline() { return hotline; }
    public void setHotline(String hotline) { this.hotline = hotline; }
    public String getGoogleReviewUrl() { return googleReviewUrl; }
    public void setGoogleReviewUrl(String googleReviewUrl) { this.googleReviewUrl = googleReviewUrl; }
    public List<String> getSuggestedKeywords() { return suggestedKeywords; }
    public void setSuggestedKeywords(List<String> suggestedKeywords) { this.suggestedKeywords = suggestedKeywords; }
    public boolean isPublicReviewEnabled() { return publicReviewEnabled; }
    public void setPublicReviewEnabled(boolean publicReviewEnabled) { this.publicReviewEnabled = publicReviewEnabled; }
    public String getReviewDirectUrl() { return reviewDirectUrl; }
    public void setReviewDirectUrl(String reviewDirectUrl) { this.reviewDirectUrl = reviewDirectUrl; }
    public String getPlaceName() { return placeName; }
    public void setPlaceName(String placeName) { this.placeName = placeName; }
    public String getPlatformName() { return platformName; }
    public void setPlatformName(String platformName) { this.platformName = platformName; }
    public UUID getReviewPlatformId() { return reviewPlatformId; }
    public void setReviewPlatformId(UUID reviewPlatformId) { this.reviewPlatformId = reviewPlatformId; }
    public RewardAwardDto getRewardAward() { return rewardAward; }
    public void setRewardAward(RewardAwardDto rewardAward) { this.rewardAward = rewardAward; }
}
