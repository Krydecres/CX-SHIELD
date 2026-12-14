package com.cxshield.backend.push;

/** Gửi thông báo đẩy thất bại. */
public class PushSendException extends RuntimeException {

	/** Mã HTTP FCM trả về; {@code 0} khi lỗi không đến từ phản hồi HTTP. */
	private final int status;

	public PushSendException(String message) {
		this(message, 0, null);
	}

	public PushSendException(String message, Throwable cause) {
		this(message, 0, cause);
	}

	public PushSendException(String message, int status, Throwable cause) {
		super(message, cause);
		this.status = status;
	}

	public int status() {
		return status;
	}

	/**
	 * Token của thiết bị không còn dùng được.
	 *
	 * <p>
	 * FCM trả {@code 404 UNREGISTERED} khi app đã bị gỡ hoặc dữ liệu ứng dụng bị
	 * xoá, và {@code 400 INVALID_ARGUMENT} khi token không đúng định dạng. Cả hai
	 * đều là lỗi vĩnh viễn: gửi lại chỉ tốn công, nên thiết bị phải bị thu hồi.
	 *
	 * <p>
	 * Cố ý **không** coi mọi lỗi 400 là token chết: một payload sai cũng trả 400,
	 * và khi đó thu hồi sẽ xoá sạch thiết bị của mọi người vì lỗi của chính mình.
	 * Chỉ nhận 400 khi nội dung lỗi nói rõ là token.
	 */
	public boolean tokenRejected() {
		if (status == 404) {
			return true;
		}
		String message = getMessage();
		return status == 400 && message != null && message.contains("registration token");
	}
}
