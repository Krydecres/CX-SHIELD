package com.cxshield.backend.privacy;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import com.fasterxml.jackson.annotation.JsonProperty;

public final class PrivacyDtos {
    private PrivacyDtos() {}
    public record Settings(@JsonProperty("auto_retention_enabled") boolean autoRetentionEnabled, @JsonProperty("show_consent") boolean showConsent, @JsonProperty("require_consent") boolean requireConsent, @JsonProperty("policy_url") String policyUrl) {}
    public record Policy(UUID id, @JsonProperty("data_type") String dataType, String action, @JsonProperty("after_days") int afterDays, boolean enabled, @JsonProperty("updated_at") OffsetDateTime updatedAt) {}
    public record UpsertPolicy(String dataType, String action, int afterDays, boolean enabled) {}
    public record SubjectRequest(UUID id, String code, @JsonProperty("customer_id") UUID customerId, String type, String channel, @JsonProperty("received_at") OffsetDateTime receivedAt,
            @JsonProperty("due_at") OffsetDateTime dueAt, String status, @JsonProperty("result_file_url") String resultFileUrl) {}
    public record CreateRequest(UUID customerId, String type, String channel) {}
    public record UpdateRequestStatus(String status, String resultFileUrl) {}
    public record RunPreview(boolean enabled, int eligibleCount, List<String> dataTypes, String message) {}
    public record RunCounts(@JsonProperty("anonymized_count") int anonymizedCount, @JsonProperty("deleted_count") int deletedCount) {}
    public record CustomerOption(UUID id, String name, String phone) {}
}
