package com.cxshield.backend.mobile;

import java.util.List;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.cxshield.backend.common.ApiResponse;
import com.cxshield.backend.mobile.PushDeviceService.DeviceView;
import com.cxshield.backend.mobile.PushDeviceService.RegisterRequest;

/** E35.1 / M6-02 — đăng ký và thu hồi thiết bị di động của người dùng đang đăng nhập. */
@RestController
@RequestMapping("/api/v1/push/devices")
public class PushDeviceController {

	private final PushDeviceService service;

	public PushDeviceController(PushDeviceService service) {
		this.service = service;
	}

	@GetMapping
	public ApiResponse<List<DeviceView>> list(@AuthenticationPrincipal Jwt jwt) {
		return ApiResponse.success(service.list(jwt));
	}

	@PostMapping
	public ApiResponse<DeviceView> register(@AuthenticationPrincipal Jwt jwt,
			@RequestBody(required = false) RegisterRequest request) {
		return ApiResponse.success("Đã đăng ký thiết bị.", service.register(jwt, request));
	}

	@DeleteMapping("/{deviceId}")
	public ApiResponse<Void> revoke(@AuthenticationPrincipal Jwt jwt, @PathVariable String deviceId) {
		service.revoke(jwt, deviceId);
		return ApiResponse.success("Đã thu hồi thiết bị.", null);
	}
}
