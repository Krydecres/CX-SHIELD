package com.cxshield.backend.segment.dto;

import com.cxshield.backend.segment.CustomerSegmentType;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class CustomerSegmentDtos {

    private CustomerSegmentDtos() {}

    public record CustomerSegmentItemDto(
            UUID id,
            UUID branchId,
            UUID customerId,
            String customerName,
            String customerPhone,
            CustomerSegmentType segment,
            Integer lastRating,
            int complaintCount,
            Instant lastInteractionAt
    ) {}

    public record CustomerSegmentPageResponse(
            List<CustomerSegmentItemDto> items,
            int page,
            int size,
            long totalElements,
            int totalPages
    ) {}

    public record CustomerComplaintItemDto(
            UUID feedbackId,
            UUID branchId,
            String commentText,
            String status,
            int urgencyLevel,
            boolean urgentCallback,
            Instant submittedAt
    ) {}
}
