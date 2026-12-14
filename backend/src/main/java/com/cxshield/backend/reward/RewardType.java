package com.cxshield.backend.reward;

import com.cxshield.backend.common.ApiException;

public enum RewardType {
	DISCOUNT_PERCENT,
	FREE_ITEM,
	GIFT,
	DISCOUNT_AMOUNT;

	public static RewardType parse(String value) {
		try {
			return valueOf(value.trim().toUpperCase());
		}
		catch (IllegalArgumentException ex) {
			throw ApiException.unprocessable("INVALID_REWARD_TYPE", "Loại quà tri ân không hợp lệ.");
		}
	}

	public void validateValue(long value) {
		if (value <= 0 || (this == DISCOUNT_PERCENT && value > 100)) {
			throw ApiException.unprocessable("INVALID_REWARD_VALUE",
					this == DISCOUNT_PERCENT ? "Phần trăm giảm phải từ 1 đến 100." : "Giá trị quà phải lớn hơn 0.");
		}
	}
}
