package com.cxshield.backend.push;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.cxshield.backend.common.ApiResponse;
import com.cxshield.backend.push.PushNotificationService.CreateRequest;
import com.cxshield.backend.push.PushNotificationService.InboxView;
import com.cxshield.backend.push.PushNotificationService.PushView;

/** E35.2 / X6-01 — hộp thư thông báo đẩy và deep link của ứng dụng. */
@RestController
@RequestMapping("/api/v1/push/notifications")
public class PushNotificationController {

	private final PushNotificationService service;

	public PushNotificationController(PushNotificationService service) {
		this.service = service;
	}

	@GetMapping
	public ApiResponse<InboxView> inbox(@AuthenticationPrincipal Jwt jwt,
			@RequestParam(required = false) String filter, @RequestParam(required = false) Integer limit) {
		return ApiResponse.success(service.inbox(jwt.getTokenValue(), userId(jwt), filter, limit));
	}

	@GetMapping("/unread-count")
	public ApiResponse<Map<String, Integer>> unread(@AuthenticationPrincipal Jwt jwt) {
		return ApiResponse.success(Map.of("unread", service.unreadCount(jwt.getTokenValue(), userId(jwt))));
	}

	@PostMapping("/{notificationId}/read")
	public ApiResponse<PushView> read(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID notificationId) {
		return ApiResponse.success("Đã đánh dấu đã đọc.", service.markRead(userId(jwt), notificationId));
	}

	@PostMapping("/read-all")
	public ApiResponse<Map<String, Integer>> readAll(@AuthenticationPrincipal Jwt jwt) {
		int changed = service.markAllRead(jwt.getTokenValue(), userId(jwt));
		return ApiResponse.success("Đã đánh dấu tất cả là đã đọc.", Map.of("changed", changed));
	}

	/** Xoá một thông báo khỏi hộp thư của chính người dùng. */
	@DeleteMapping("/{notificationId}")
	public ApiResponse<Map<String, Boolean>> delete(@AuthenticationPrincipal Jwt jwt,
			@PathVariable UUID notificationId) {
		service.delete(userId(jwt), notificationId);
		return ApiResponse.success("Đã xoá thông báo.", Map.of("deleted", true));
	}

	/** Gửi thông báo từ màn hình quản trị (chủ cơ sở / quản lý chi nhánh). */
	@PostMapping
	public ApiResponse<List<PushView>> create(@AuthenticationPrincipal Jwt jwt,
			@RequestBody(required = false) CreateRequest request) {
		return ApiResponse.success("Đã tạo thông báo.", service.create(jwt.getTokenValue(), userId(jwt), request));
	}

	private static UUID userId(Jwt jwt) {
		return UUID.fromString(jwt.getSubject());
	}
}
