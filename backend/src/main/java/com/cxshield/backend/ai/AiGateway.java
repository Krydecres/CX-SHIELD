package com.cxshield.backend.ai;

/**
 * Cổng gọi mô hình AI (Google Gemini). Tách giao diện để dịch vụ nghiệp vụ test được mà không gọi mạng.
 */
public interface AiGateway {

	/** Có khoá GEMINI_API_KEY hay chưa. */
	boolean configured();

	/** Tên model đang dùng (hiển thị trên báo cáo). */
	String model();

	/**
	 * Gửi yêu cầu và nhận kết quả JSON đúng cấu trúc {@code type} (structured outputs).
	 * @throws AiException khi chưa cấu hình, mô hình từ chối hoặc dịch vụ lỗi
	 */
	<T> T structured(String system, String prompt, Class<T> type, long maxTokens);

	/** Lỗi AI kèm thông điệp tiếng Việt cho người dùng. */
	class AiException extends RuntimeException {

		private static final long serialVersionUID = 1L;

		private final String code;

		public AiException(String code, String message) {
			super(message);
			this.code = code;
		}

		public AiException(String code, String message, Throwable cause) {
			super(message, cause);
			this.code = code;
		}

		public String code() {
			return code;
		}

	}

}
