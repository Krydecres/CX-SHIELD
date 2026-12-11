package com.cxshield.backend.supabase;

/**
 * Lỗi khi đọc/ghi CSDL qua JDBC. {@code code} là mã SQLSTATE của PostgreSQL (hoặc mã PGRSTxxx cho lỗi tham số
 * truy vấn), {@code status} là mã HTTP tương ứng như PostgREST từng trả về.
 */
public class SupabaseException extends RuntimeException {

	public static final String UNIQUE_VIOLATION = "23505";
	public static final String INSUFFICIENT_PRIVILEGE = "42501";

	private final int status;
	private final String code;

	public SupabaseException(int status, String code, String message) {
		super(message);
		this.status = status;
		this.code = code;
	}

	public int getStatus() {
		return status;
	}

	public String getCode() {
		return code;
	}

	public boolean isUniqueViolation() {
		return UNIQUE_VIOLATION.equals(code);
	}

	public boolean isPermissionDenied() {
		return status == 403 || INSUFFICIENT_PRIVILEGE.equals(code);
	}

}
