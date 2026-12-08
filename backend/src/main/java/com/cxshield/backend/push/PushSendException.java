package com.cxshield.backend.push;

/** Gửi thông báo đẩy thất bại. */
public class PushSendException extends RuntimeException {

	public PushSendException(String message) {
		super(message);
	}

	public PushSendException(String message, Throwable cause) {
		super(message, cause);
	}
}
