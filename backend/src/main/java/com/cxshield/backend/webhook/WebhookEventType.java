package com.cxshield.backend.webhook;

public enum WebhookEventType {
	NEW_REVIEW("new_review"),
	ONE_STAR_ALERT("one_star_alert"),
	VOUCHER_USED("voucher_used");

	private final String code;

	WebhookEventType(String code) {
		this.code = code;
	}

	public String code() {
		return code;
	}

	public static WebhookEventType fromCode(String code) {
		if (code == null) {
			throw new IllegalArgumentException("Event type không được để trống.");
		}
		for (WebhookEventType type : values()) {
			if (type.code.equalsIgnoreCase(code.trim())) {
				return type;
			}
		}
		throw new IllegalArgumentException("Event type không hợp lệ: " + code);
	}
}
