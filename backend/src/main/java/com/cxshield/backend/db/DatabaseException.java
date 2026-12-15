package com.cxshield.backend.db;

import java.sql.SQLException;

import org.springframework.dao.DataAccessException;

/**
 * Lỗi khi đọc/ghi CSDL qua JDBC. {@code code} là mã SQLSTATE của PostgreSQL (vd. 23505 trùng khoá,
 * 42501 thiếu quyền RLS), {@code status} là mã HTTP tương ứng.
 */
public class DatabaseException extends RuntimeException {

	public static final String UNIQUE_VIOLATION = "23505";
	public static final String FOREIGN_KEY_VIOLATION = "23503";
	public static final String INSUFFICIENT_PRIVILEGE = "42501";

	private final int status;
	private final String code;

	public DatabaseException(int status, String code, String message) {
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

	public boolean isForeignKeyViolation() {
		return FOREIGN_KEY_VIOLATION.equals(code);
	}

	public boolean isPermissionDenied() {
		return status == 403 || INSUFFICIENT_PRIVILEGE.equals(code);
	}

	/** Đổi lỗi JDBC thành {@link DatabaseException}, giữ SQLSTATE và gán mã HTTP. */
	public static DatabaseException from(DataAccessException ex, String role) {
		SQLException sql = findSqlException(ex);
		if (sql == null) {
			return new DatabaseException(500, null, ex.getMessage());
		}
		String state = sql.getSQLState();
		return new DatabaseException(httpStatus(state, role), state, serverMessage(sql));
	}

	static int httpStatus(String state, String role) {
		if (state == null) {
			return 500;
		}
		if (state.equals(INSUFFICIENT_PRIVILEGE)) {
			return "anon".equals(role) ? 401 : 403;
		}
		if (state.equals(UNIQUE_VIOLATION) || state.equals("23503")) {
			return 409;
		}
		if (state.equals("42P01") || state.equals("42883")) {
			return 404;
		}
		if (state.startsWith("08") || state.startsWith("53") || state.startsWith("57")) {
			return 503;
		}
		if (state.startsWith("22") || state.startsWith("23") || state.startsWith("42") || state.startsWith("P0")) {
			return 400;
		}
		return 500;
	}

	private static SQLException findSqlException(Throwable ex) {
		Throwable current = ex;
		while (current != null) {
			if (current instanceof SQLException sql) {
				return sql;
			}
			current = current.getCause();
		}
		return null;
	}

	/** Bỏ tiền tố "ERROR: " và các dòng Detail/Hint mà driver JDBC thêm vào. */
	private static String serverMessage(SQLException sql) {
		String message = sql.getMessage() == null ? "" : sql.getMessage();
		int newline = message.indexOf('\n');
		if (newline >= 0) {
			message = message.substring(0, newline);
		}
		return message.startsWith("ERROR: ") ? message.substring(7) : message;
	}

}
