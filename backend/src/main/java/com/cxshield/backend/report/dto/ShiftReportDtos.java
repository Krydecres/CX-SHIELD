package com.cxshield.backend.report.dto;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public final class ShiftReportDtos {

	private ShiftReportDtos() {
	}

	/**
	 * Số liệu một nhóm (ca hoặc thu ngân). Tiền tính bằng VND. Tỷ lệ là phần trăm 0–100, null khi mẫu số bằng 0.
	 * reviewRate = số lượt đánh giá / số hoá đơn (tỷ lệ xin được đánh giá).
	 */
	public record GroupMetrics(UUID id, String name, String detail, long transactionCount, long revenue,
			Long avgBill, long ratingCount, long fiveStarCount, Double fiveStarRate, Double satisfiedRate,
			Double avgStars, Double reviewRate) {
	}

	public record ShiftReportResponse(UUID branchId, LocalDate from, LocalDate to, GroupMetrics total,
			List<GroupMetrics> shifts, List<GroupMetrics> cashiers) {
	}

}
