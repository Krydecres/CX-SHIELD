package com.cxshield.backend.account;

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

import com.cxshield.backend.account.dto.AccountDtos.AddStaffRequest;
import com.cxshield.backend.account.dto.AccountDtos.RoleResponse;
import com.cxshield.backend.account.dto.AccountDtos.StaffInvitationResponse;
import com.cxshield.backend.account.dto.AccountDtos.StaffMemberResponse;
import com.cxshield.backend.account.dto.AccountDtos.UpdateStaffRequest;

import jakarta.validation.Valid;

/**
 * API phân quyền vai trò và quản lý nhân sự (E7.3 · D3-04).
 */
@RestController
@RequestMapping("/api/v1/businesses/{businessId}")
public class StaffController {

	private final StaffService staffService;

	public StaffController(StaffService staffService) {
		this.staffService = staffService;
	}

	@GetMapping("/roles")
	public List<RoleResponse> roles(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID businessId) {
		return staffService.listRoles(jwt.getTokenValue(), AccountController.userId(jwt), businessId);
	}

	@GetMapping("/staff")
	public List<StaffMemberResponse> staff(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID businessId) {
		return staffService.listStaff(jwt.getTokenValue(), AccountController.userId(jwt), businessId);
	}

	@PostMapping("/staff")
	@ResponseStatus(HttpStatus.CREATED)
	public StaffMemberResponse addStaff(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID businessId,
			@Valid @RequestBody AddStaffRequest request) {
		return staffService.addStaff(jwt.getTokenValue(), AccountController.userId(jwt), businessId, request);
	}

	@PutMapping("/staff/{membershipId}")
	public StaffMemberResponse updateStaff(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID businessId,
			@PathVariable UUID membershipId, @Valid @RequestBody UpdateStaffRequest request) {
		return staffService.updateStaff(jwt.getTokenValue(), AccountController.userId(jwt), businessId, membershipId,
				request);
	}

	@GetMapping("/staff-invitations")
	public List<StaffInvitationResponse> invitations(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID businessId) {
		return staffService.listInvitations(jwt.getTokenValue(), AccountController.userId(jwt), businessId);
	}

	@PostMapping("/staff/invitations")
	@ResponseStatus(HttpStatus.CREATED)
	public StaffInvitationResponse inviteStaff(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID businessId,
			@Valid @RequestBody AddStaffRequest request) {
		return staffService.inviteStaff(jwt.getTokenValue(), AccountController.userId(jwt), businessId, request);
	}

	@DeleteMapping("/staff-invitations/{invitationId}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	public void cancelInvitation(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID businessId,
			@PathVariable UUID invitationId) {
		staffService.cancelInvitation(jwt.getTokenValue(), AccountController.userId(jwt), businessId, invitationId);
	}

}
