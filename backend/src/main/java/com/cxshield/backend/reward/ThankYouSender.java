package com.cxshield.backend.reward;

/**
 * Giao diện gửi tin nhắn cảm ơn kèm mã Voucher qua Zalo ZNS hoặc SMS.
 */
public interface ThankYouSender {

	SendOutcome send(String channel, String phone, String content, String voucherCode);

	record SendOutcome(String status, boolean simulated, String providerMsgId, String errorMessage) {

		public static SendOutcome sent(String providerMsgId) {
			return new SendOutcome("SENT", false, providerMsgId, null);
		}

		public static SendOutcome simulatedPending(String reason) {
			return new SendOutcome("PENDING", true, null, reason);
		}

		public static SendOutcome failed(String errorMessage) {
			return new SendOutcome("FAILED", false, null, errorMessage);
		}

	}

}
