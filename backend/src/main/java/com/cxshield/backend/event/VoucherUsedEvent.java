package com.cxshield.backend.event;

import java.time.Instant;
import java.util.UUID;

public class VoucherUsedEvent {

	private final UUID voucherId;
	private final String voucherCode;
	private final UUID businessId;
	private final UUID branchId;
	private final UUID customerId;
	private final Instant usedAt;

	public VoucherUsedEvent(UUID voucherId, String voucherCode, UUID businessId, UUID branchId, UUID customerId,
			Instant usedAt) {
		this.voucherId = voucherId;
		this.voucherCode = voucherCode;
		this.businessId = businessId;
		this.branchId = branchId;
		this.customerId = customerId;
		this.usedAt = usedAt;
	}

	public UUID getVoucherId() {
		return voucherId;
	}

	public String getVoucherCode() {
		return voucherCode;
	}

	public UUID getBusinessId() {
		return businessId;
	}

	public UUID getBranchId() {
		return branchId;
	}

	public UUID getCustomerId() {
		return customerId;
	}

	public Instant getUsedAt() {
		return usedAt;
	}

}
