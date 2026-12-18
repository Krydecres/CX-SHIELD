package com.cxshield.backend.shift;

import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.cxshield.backend.shift.ShiftService.ShiftRequest;
import com.cxshield.backend.shift.ShiftService.ShiftResponse;

/** Ca làm việc của chi nhánh (dùng ở D5-09 và D5-05). */
@RestController
@RequestMapping("/api/v1/businesses/{businessId}/branches/{branchId}/shifts")
public class ShiftController {

	private final ShiftService service;

	public ShiftController(ShiftService service) {
		this.service = service;
	}

	@GetMapping
	public List<ShiftResponse> list(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID businessId,
			@PathVariable UUID branchId) {
		return service.list(jwt.getTokenValue(), userId(jwt), businessId, branchId);
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	public ShiftResponse create(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID businessId,
			@PathVariable UUID branchId, @RequestBody ShiftRequest request) {
		return service.create(jwt.getTokenValue(), userId(jwt), businessId, branchId, request);
	}

	@PutMapping("/{shiftId}")
	public ShiftResponse update(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID businessId,
			@PathVariable UUID branchId, @PathVariable UUID shiftId, @RequestBody ShiftRequest request) {
		return service.update(jwt.getTokenValue(), userId(jwt), businessId, branchId, shiftId, request);
	}

	@DeleteMapping("/{shiftId}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	public void delete(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID businessId, @PathVariable UUID branchId,
			@PathVariable UUID shiftId) {
		service.delete(jwt.getTokenValue(), userId(jwt), businessId, branchId, shiftId);
	}

	private static UUID userId(Jwt jwt) {
		return UUID.fromString(jwt.getSubject());
	}

}
