package com.cxshield.backend.event;

import java.time.Instant;
import java.util.UUID;

public class ReviewSubmittedEvent {

	private final UUID responseId;
	private final UUID branchId;
	private final UUID businessId;
	private final int starRating;
	private final Instant occurredAt;

	public ReviewSubmittedEvent(UUID responseId, UUID branchId, UUID businessId, int starRating, Instant occurredAt) {
		this.responseId = responseId;
		this.branchId = branchId;
		this.businessId = businessId;
		this.starRating = starRating;
		this.occurredAt = occurredAt;
	}

	public UUID getResponseId() {
		return responseId;
	}

	public UUID getBranchId() {
		return branchId;
	}

	public UUID getBusinessId() {
		return businessId;
	}

	public int getStarRating() {
		return starRating;
	}

	public Instant getOccurredAt() {
		return occurredAt;
	}

}
