package com.cxshield.backend.common;

import java.util.LinkedHashMap;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.FieldError;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingPathVariableException;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.ServletRequestBindingException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import com.cxshield.backend.db.DatabaseException;

@RestControllerAdvice
public class GlobalExceptionHandler {

	private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

	@ExceptionHandler(NoResourceFoundException.class)
	public ResponseEntity<ApiErrorResponse> handleNotFound(NoResourceFoundException ex) {
		return ResponseEntity.status(HttpStatus.NOT_FOUND)
				.body(new ApiErrorResponse("NOT_FOUND", "Đường dẫn không tồn tại."));
	}

	@ExceptionHandler(HttpRequestMethodNotSupportedException.class)
	public ResponseEntity<ApiErrorResponse> handleMethodNotSupported(HttpRequestMethodNotSupportedException ex) {
		return ResponseEntity.status(HttpStatus.METHOD_NOT_ALLOWED)
				.body(new ApiErrorResponse("METHOD_NOT_ALLOWED", "Phương thức HTTP không được hỗ trợ."));
	}

	@ExceptionHandler(ApiException.class)
	ResponseEntity<ApiErrorResponse> handleApi(ApiException ex) {
		return ResponseEntity.status(ex.getStatus()).body(new ApiErrorResponse(ex.getCode(), ex.getMessage()));
	}

	/** SCRUM-623: ánh xạ ResponseStatusException thành HTTP status gốc thay vì rơi vào handler 500. */
	@ExceptionHandler(ResponseStatusException.class)
	ResponseEntity<ApiErrorResponse> handleResponseStatus(ResponseStatusException ex) {
		HttpStatus status = HttpStatus.resolve(ex.getStatusCode().value());
		if (status == null) {
			status = HttpStatus.BAD_REQUEST;
		}
		String code = switch (status) {
			case NOT_FOUND -> "NOT_FOUND";
			case FORBIDDEN -> "FORBIDDEN";
			case UNAUTHORIZED -> "UNAUTHORIZED";
			case CONFLICT -> "CONFLICT";
			case UNPROCESSABLE_ENTITY -> "UNPROCESSABLE_ENTITY";
			default -> "BAD_REQUEST";
		};
		String message = ex.getReason() != null && !ex.getReason().isBlank() ? ex.getReason() : status.getReasonPhrase();
		return ResponseEntity.status(status).body(new ApiErrorResponse(code, message));
	}

	@ExceptionHandler(IllegalArgumentException.class)
	ResponseEntity<ApiResponse<Void>> handleIllegalArgument(IllegalArgumentException ex) {
		return ResponseEntity.badRequest().body(ApiResponse.error(ex.getMessage()));
	}

	@ExceptionHandler(MethodArgumentNotValidException.class)
	ResponseEntity<ApiErrorResponse> handleValidation(MethodArgumentNotValidException ex) {
		Map<String, String> fieldErrors = new LinkedHashMap<>();
		for (FieldError error : ex.getBindingResult().getFieldErrors()) {
			fieldErrors.putIfAbsent(error.getField(), error.getDefaultMessage());
		}
		return ResponseEntity.badRequest()
			.body(new ApiErrorResponse("VALIDATION_ERROR", "Dữ liệu chưa hợp lệ, vui lòng kiểm tra lại.", fieldErrors));
	}

	@ExceptionHandler({
		HttpMessageNotReadableException.class,
		MethodArgumentTypeMismatchException.class,
		MissingServletRequestParameterException.class,
		MissingRequestHeaderException.class,
		MissingPathVariableException.class,
		ServletRequestBindingException.class
	})
	ResponseEntity<ApiErrorResponse> handleBadInput(Exception ex) {
		// SCRUM-564: Jackson deserialize enum RewardType thất bại phải trả 422
		// INVALID_REWARD_TYPE thay vì 400 chung chung.
		if (isRewardTypeBindingFailure(ex)) {
			return ResponseEntity.unprocessableEntity()
				.body(new ApiErrorResponse("INVALID_REWARD_TYPE", "Loại quà tri ân không hợp lệ."));
		}
		return ResponseEntity.badRequest()
			.body(new ApiErrorResponse("BAD_REQUEST", "Yêu cầu không hợp lệ hoặc thiếu tham số bắt buộc."));
	}

	private static boolean isRewardTypeBindingFailure(Throwable ex) {
		for (Throwable cause = ex; cause != null; cause = cause.getCause()) {
			if (cause instanceof com.fasterxml.jackson.databind.exc.InvalidFormatException invalid
					&& invalid.getTargetType() == com.cxshield.backend.reward.RewardType.class) {
				return true;
			}
			String message = cause.getMessage();
			if (message != null && message.contains("RewardType")) {
				return true;
			}
		}
		return false;
	}

	@ExceptionHandler(DatabaseException.class)
	ResponseEntity<ApiErrorResponse> handleSupabase(DatabaseException ex) {
		if (ex.isUniqueViolation()) {
			return ResponseEntity.status(HttpStatus.CONFLICT)
				.body(new ApiErrorResponse("CONFLICT", "Giá trị này đã tồn tại trong cơ sở."));
		}
		if (ex.isPermissionDenied()) {
			return ResponseEntity.status(HttpStatus.FORBIDDEN)
				.body(new ApiErrorResponse("FORBIDDEN", "Bạn không có quyền thực hiện thao tác này."));
		}
		if (ex.getStatus() == HttpStatus.UNAUTHORIZED.value()) {
			return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
				.body(new ApiErrorResponse("UNAUTHORIZED", "Phiên đăng nhập đã hết hạn, vui lòng đăng nhập lại."));
		}
		log.error("Supabase error status={} code={}: {}", ex.getStatus(), ex.getCode(), ex.getMessage());
		return ResponseEntity.status(HttpStatus.BAD_GATEWAY)
			.body(new ApiErrorResponse("UPSTREAM_ERROR", "Không kết nối được cơ sở dữ liệu, vui lòng thử lại."));
	}

	@ExceptionHandler(Exception.class)
	ResponseEntity<ApiErrorResponse> handleGeneralException(Exception ex) {
		log.error("Unhandled exception: ", ex);
		return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
			.body(new ApiErrorResponse("INTERNAL_ERROR", "Đã xảy ra lỗi máy chủ, vui lòng thử lại sau."));
	}

}
