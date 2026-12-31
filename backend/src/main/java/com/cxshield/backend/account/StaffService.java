package com.cxshield.backend.account;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;

import com.cxshield.backend.account.AccountRepository.BranchRow;
import com.cxshield.backend.account.AccountRepository.MembershipRow;
import com.cxshield.backend.account.StaffRepository.BranchAccessRef;
import com.cxshield.backend.account.StaffRepository.RegisteredUserRow;
import com.cxshield.backend.account.StaffRepository.RoleRow;
import com.cxshield.backend.account.StaffRepository.StaffInvitationRow;
import com.cxshield.backend.account.StaffRepository.StaffMembershipRow;
import com.cxshield.backend.account.dto.AccountDtos.AddStaffRequest;
import com.cxshield.backend.account.dto.AccountDtos.RoleResponse;
import com.cxshield.backend.account.dto.AccountDtos.StaffInvitationResponse;
import com.cxshield.backend.account.dto.AccountDtos.StaffMemberResponse;
import com.cxshield.backend.account.dto.AccountDtos.UpdateStaffRequest;
import com.cxshield.backend.audit.AuditLogService;
import com.cxshield.backend.common.ApiException;
import com.cxshield.backend.config.CxShieldProperties;
import com.cxshield.backend.db.DatabaseException;

/**
 * Quản lý vai trò và nhân sự thuộc cơ sở kinh doanh (E7.3 · D3-04).
 */
@Service
public class StaffService {

	private static final Logger log = LoggerFactory.getLogger(StaffService.class);

	static final String OWNER = "OWNER";
	static final String ACTIVE = "ACTIVE";
	static final String INACTIVE = "INACTIVE";
	static final List<String> ROLE_ORDER = List.of(OWNER, "BRANCH_MANAGER", "SHIFT_MANAGER", "CS_STAFF", "CASHIER",
			"SERVER");

	private final AccountRepository accountRepository;
	private final StaffRepository staffRepository;
	private final AuditLogService auditLogService;

	@Autowired(required = false)
	private ObjectProvider<JavaMailSender> mailSenderProvider;

	@Autowired(required = false)
	private CxShieldProperties properties;

	@Autowired
	public StaffService(AccountRepository accountRepository, StaffRepository staffRepository,
			AuditLogService auditLogService) {
		this.accountRepository = accountRepository;
		this.staffRepository = staffRepository;
		this.auditLogService = auditLogService;
	}

	StaffService(AccountRepository accountRepository, StaffRepository staffRepository,
			AuditLogService auditLogService, ObjectProvider<JavaMailSender> mailSenderProvider,
			CxShieldProperties properties) {
		this(accountRepository, staffRepository, auditLogService);
		this.mailSenderProvider = mailSenderProvider;
		this.properties = properties;
	}

	/**
	 * Lấy danh sách 6 vai trò và ma trận quyền tương ứng (chỉ đọc).
	 */
	public List<RoleResponse> listRoles(String token, UUID userId, UUID businessId) {
		requireMembership(token, userId, businessId);
		return staffRepository.findRoles(token, businessId)
			.stream()
			.sorted(Comparator.comparingInt(role -> roleOrderIndex(role.name())))
			.map(role -> new RoleResponse(role.id(), role.name(),
					role.permissions() == null ? List.of() : List.copyOf(role.permissions())))
			.toList();
	}

	/**
	 * Lấy danh sách nhân sự thuộc cơ sở. Mọi thành viên đang hoạt động của cơ sở đều được xem.
	 */
	public List<StaffMemberResponse> listStaff(String token, UUID userId, UUID businessId) {
		requireMembership(token, userId, businessId);
		return staffRepository.findStaffMemberships(token, businessId)
			.stream()
			.map(StaffService::toStaffResponse)
			.toList();
	}

	/**
	 * Thêm nhân sự bằng email của tài khoản đã đăng ký. Chỉ Chủ cơ sở (OWNER) được phép thực hiện.
	 */
	public StaffMemberResponse addStaff(String token, UUID userId, UUID businessId, AddStaffRequest request) {
		MembershipRow actorMembership = requireOwner(token, userId, businessId);

		String roleName = normalizeRole(request.role());
		RoleRow role = requireBusinessRole(token, businessId, roleName);
		List<UUID> resolvedBranchIds = validateBranchAssignments(token, businessId, roleName, ACTIVE,
				request.branchIds());
		String staffCode = blankToNull(request.staffCode());
		String email = request.email().trim().toLowerCase(Locale.ROOT);

		RegisteredUserRow targetUser = staffRepository.findRegisteredUserByEmail(email)
			.orElseThrow(() -> ApiException.notFound("USER_NOT_FOUND",
					"Không tìm thấy tài khoản đã đăng ký với email này."));

		StaffMembershipRow existing = staffRepository.findMembershipByUser(token, businessId, targetUser.id())
			.orElse(null);

		if (existing != null && existing.deletedAt() == null && ACTIVE.equals(existing.status())) {
			throw ApiException.conflict("STAFF_ALREADY_EXISTS", "Nhân sự này đã tồn tại trong cơ sở.");
		}

		UUID targetMembershipId = existing != null ? existing.id() : null;
		UUID savedMembershipId = saveMembershipSafely(token, businessId, targetMembershipId, targetUser.id(), role.id(),
				ACTIVE, staffCode, resolvedBranchIds, true);

		StaffMemberResponse saved = staffRepository.findMembershipById(token, businessId, savedMembershipId)
			.map(StaffService::toStaffResponse)
			.orElseThrow(() -> new IllegalStateException("Không đọc lại được thông tin nhân sự vừa thêm."));
		auditLogService.record(businessId, userId, actorMembership.roleName(), "CREATE", "MEMBERSHIP",
				saved.membershipId().toString(), null, null, staffSnapshot(saved), null);
		return saved;
	}

	/**
	 * SCRUM-624 (E7.3): danh sách lời mời nhân sự qua email đang chờ người được mời đăng ký.
	 */
	public List<StaffInvitationResponse> listInvitations(String token, UUID userId, UUID businessId) {
		requireMembership(token, userId, businessId);
		Map<UUID, String> branchNameById = branchNames(token, businessId);
		return staffRepository.findPendingInvitations(businessId).stream()
			.map(row -> toInvitationResponse(row, branchNameById, false))
			.toList();
	}

	/**
	 * SCRUM-624 (E7.3): mời nhân sự qua email (dùng cho email chưa có tài khoản; khi người dùng đăng ký/đăng nhập lần đầu sẽ tự nhận quyền).
	 */
	public StaffInvitationResponse inviteStaff(String token, UUID userId, UUID businessId, AddStaffRequest request) {
		MembershipRow actorMembership = requireOwner(token, userId, businessId);

		String roleName = normalizeRole(request.role());
		RoleRow role = requireBusinessRole(token, businessId, roleName);
		List<UUID> resolvedBranchIds = validateBranchAssignments(token, businessId, roleName, ACTIVE,
				request.branchIds());
		String staffCode = blankToNull(request.staffCode());
		String email = request.email().trim().toLowerCase(Locale.ROOT);

		if (staffRepository.findRegisteredUserByEmail(email).isPresent()) {
			throw ApiException.conflict("USER_ALREADY_REGISTERED",
					"Email này đã có tài khoản, vui lòng thêm trực tiếp vào danh sách nhân sự.");
		}

		StaffInvitationRow saved = staffRepository.savePendingInvitation(businessId, email, role.id(),
				resolvedBranchIds, staffCode, userId);
		String brandName = actorMembership.businesses() != null && actorMembership.businesses().brandName() != null
				? actorMembership.businesses().brandName()
				: "CX-SHIELD";
		boolean emailSent = sendInvitationEmail(email, brandName, roleName);

		auditLogService.record(businessId, userId, actorMembership.roleName(), "CREATE", "STAFF_INVITATION",
				saved.id().toString(), null, null,
				Map.of("email", email, "role", roleName, "branchIds", resolvedBranchIds, "emailSent", emailSent),
				"Gửi lời mời nhân sự qua email");

		Map<UUID, String> branchNameById = branchNames(token, businessId);
		return toInvitationResponse(saved, branchNameById, emailSent);
	}

	public void cancelInvitation(String token, UUID userId, UUID businessId, UUID invitationId) {
		MembershipRow actorMembership = requireOwner(token, userId, businessId);
		if (!staffRepository.cancelPendingInvitation(businessId, invitationId)) {
			throw ApiException.notFound("INVITATION_NOT_FOUND", "Không tìm thấy lời mời đang chờ hoặc đã được hủy.");
		}
		auditLogService.record(businessId, userId, actorMembership.roleName(), "DELETE", "STAFF_INVITATION",
				invitationId.toString(), null, Map.of("status", "PENDING"), Map.of("status", "CANCELLED"),
				"Hủy lời mời nhân sự qua email");
	}

	/** Tự động kích hoạt mọi lời mời PENDING khớp email khi nhân viên mới đăng ký / đăng nhập. */
	public void claimPendingInvitations(UUID userId, String rawEmail) {
		if (userId == null || rawEmail == null || rawEmail.isBlank() || !staffRepository.isDbEnabled()) {
			return;
		}
		String email = rawEmail.trim().toLowerCase(Locale.ROOT);
		try {
			for (StaffInvitationRow invitation : staffRepository.findPendingInvitationsByEmail(email)) {
				staffRepository.acceptPendingInvitationForUser(invitation, userId);
			}
		}
		catch (RuntimeException ex) {
			log.warn("Không tự động kích hoạt lời mời cho {}: {}", email, ex.getMessage());
		}
	}

	private static String roleLabel(String roleName) {
		return switch (roleName) {
			case "OWNER" -> "Chủ cơ sở";
			case "BRANCH_MANAGER" -> "Quản lý chi nhánh";
			case "SHIFT_MANAGER" -> "Quản lý ca";
			case "CS_STAFF" -> "Nhân viên CSKH";
			case "CASHIER" -> "Thu ngân";
			case "SERVER" -> "Nhân viên phục vụ";
			default -> roleName;
		};
	}

	private boolean sendInvitationEmail(String email, String brandName, String roleName) {
		if (mailSenderProvider == null || properties == null || properties.mail() == null
				|| !properties.mail().enabled()) {
			return false;
		}
		JavaMailSender mailSender = mailSenderProvider.getIfAvailable();
		if (mailSender == null) {
			return false;
		}
		String registerBase = properties.frontend() != null && properties.frontend().url() != null
				&& !properties.frontend().url().isBlank()
						? properties.frontend().url().trim()
						: "http://localhost:3000";
		SimpleMailMessage msg = new SimpleMailMessage();
		msg.setFrom(properties.mail().from());
		msg.setTo(email);
		msg.setSubject("Lời mời tham gia đội ngũ " + brandName + " trên CX-SHIELD");
		msg.setText("Xin chào,\n\nBạn được mời tham gia cơ sở " + brandName + " với vai trò " + roleLabel(roleName)
				+ ".\nVui lòng đăng ký hoặc đăng nhập bằng email " + email + " tại " + registerBase
				+ " để hệ thống tự động kích hoạt quyền truy cập của bạn.");
		try {
			mailSender.send(msg);
			return true;
		}
		catch (MailException ex) {
			log.warn("Không gửi được email mời nhân sự tới {}: {}", email, ex.getMessage());
			return false;
		}
	}

	private Map<UUID, String> branchNames(String token, UUID businessId) {
		Map<UUID, String> map = new LinkedHashMap<>();
		for (BranchRow b : accountRepository.findBranches(token, businessId)) {
			map.put(b.id(), b.name());
		}
		return map;
	}

	private static StaffInvitationResponse toInvitationResponse(StaffInvitationRow row, Map<UUID, String> branchNameById,
			boolean emailSent) {
		List<UUID> ids = row.branchIds() == null ? List.of() : List.copyOf(row.branchIds());
		List<String> names = ids.stream()
			.map(id -> branchNameById.getOrDefault(id, id.toString()))
			.toList();
		return new StaffInvitationResponse(row.id(), row.businessId(), row.email(), row.roleName(), row.staffCode(),
				row.status(), ids, names, emailSent, row.createdAt());
	}

	/**
	 * Cập nhật vai trò, chi nhánh phụ trách hoặc trạng thái ACTIVE/INACTIVE của nhân sự.
	 * Bảo vệ không vô hiệu hóa hoặc hạ quyền Chủ cơ sở cuối cùng và giữ nguyên lịch sử khi INACTIVE.
	 */
	public StaffMemberResponse updateStaff(String token, UUID userId, UUID businessId, UUID membershipId,
			UpdateStaffRequest request) {
		MembershipRow actorMembership = requireOwner(token, userId, businessId);

		StaffMembershipRow target = staffRepository.findMembershipById(token, businessId, membershipId)
			.orElseThrow(() -> ApiException.notFound("STAFF_NOT_FOUND", "Không tìm thấy nhân sự trong cơ sở."));

		String newRole = normalizeRole(request.role());
		String newStatus = request.status().trim().toUpperCase(Locale.ROOT);
		RoleRow role = requireBusinessRole(token, businessId, newRole);

		boolean targetIsActiveOwner = ACTIVE.equals(target.status()) && OWNER.equals(target.roleName());
		boolean losesActiveOwner = !ACTIVE.equals(newStatus) || !OWNER.equals(newRole);
		if (targetIsActiveOwner && losesActiveOwner) {
			long activeOwnerCount = staffRepository.findStaffMemberships(token, businessId)
				.stream()
				.filter(m -> ACTIVE.equals(m.status()) && OWNER.equals(m.roleName()))
				.count();
			if (activeOwnerCount <= 1) {
				throw ApiException.conflict("LAST_OWNER_REQUIRED",
						"Không thể vô hiệu hóa hoặc hạ quyền Chủ cơ sở cuối cùng.");
			}
		}

		List<UUID> resolvedBranchIds = null;
		if (ACTIVE.equals(newStatus)) {
			resolvedBranchIds = validateBranchAssignments(token, businessId, newRole, newStatus, request.branchIds());
		}

		String effectiveStaffCode = request.staffCode() != null ? blankToNull(request.staffCode()) : target.staffCode();

		// Khi ngưng kích hoạt (INACTIVE), replaceBranches = false để giữ nguyên lịch sử branch_access.
		saveMembershipSafely(token, businessId, membershipId, target.userId(), role.id(), newStatus, effectiveStaffCode,
				resolvedBranchIds != null ? resolvedBranchIds : List.of(), resolvedBranchIds != null);

		StaffMemberResponse updated = staffRepository.findMembershipById(token, businessId, membershipId)
			.map(StaffService::toStaffResponse)
			.orElseThrow(() -> new IllegalStateException("Không đọc lại được thông tin nhân sự vừa cập nhật."));
		auditLogService.record(businessId, userId, actorMembership.roleName(), "UPDATE", "MEMBERSHIP",
				updated.membershipId().toString(), null, staffSnapshot(toStaffResponse(target)),
				staffSnapshot(updated), null);
		return updated;
	}

	private UUID saveMembershipSafely(String token, UUID businessId, UUID membershipId, UUID userId, UUID roleId,
			String status, String staffCode, List<UUID> branchIds, boolean replaceBranches) {
		try {
			UUID savedId = staffRepository.upsertStaffMembership(token, businessId, membershipId, userId, roleId,
					status, staffCode, branchIds, replaceBranches);
			if (savedId == null) {
				throw new IllegalStateException("Không nhận được mã nhân sự sau khi lưu.");
			}
			return savedId;
		}
		catch (DatabaseException ex) {
			String msg = ex.getMessage() == null ? "" : ex.getMessage();
			if (ex.isUniqueViolation()) {
				throw ApiException.conflict("STAFF_ALREADY_EXISTS", "Nhân sự này đã tồn tại trong cơ sở.");
			}
			if (msg.contains("LAST_OWNER_REQUIRED")) {
				throw ApiException.conflict("LAST_OWNER_REQUIRED",
						"Không thể vô hiệu hóa hoặc hạ quyền Chủ cơ sở cuối cùng.");
			}
			if (msg.contains("STAFF_NOT_FOUND")) {
				throw ApiException.notFound("STAFF_NOT_FOUND", "Không tìm thấy nhân sự trong cơ sở.");
			}
			if (msg.contains("BRANCH_REQUIRED")) {
				throw ApiException.badRequest("BRANCH_REQUIRED",
						"Vui lòng chọn ít nhất một chi nhánh cho vai trò này.");
			}
			if (msg.contains("INVALID_BRANCH")) {
				throw ApiException.badRequest("INVALID_BRANCH",
						"Chi nhánh được gán không tồn tại hoặc không thuộc cơ sở.");
			}
			if (msg.contains("INVALID_ROLE")) {
				throw ApiException.badRequest("INVALID_ROLE", "Vai trò không hợp lệ trong cơ sở.");
			}
			if (ex.isPermissionDenied()) {
				throw ApiException.forbidden("Chỉ Chủ cơ sở được phép phân quyền và quản lý nhân sự.");
			}
			throw ex;
		}
	}

	private MembershipRow requireMembership(String token, UUID userId, UUID businessId) {
		return accountRepository.findActiveMemberships(token, userId)
			.stream()
			.filter(membership -> businessId.equals(membership.businessId()))
			.findFirst()
			.orElseThrow(() -> ApiException.notFound("BUSINESS_NOT_FOUND", "Không tìm thấy cơ sở."));
	}

	private MembershipRow requireOwner(String token, UUID userId, UUID businessId) {
		MembershipRow membership = requireMembership(token, userId, businessId);
		if (!OWNER.equals(membership.roleName())) {
			throw ApiException.forbidden("Chỉ Chủ cơ sở được phép quản lý nhân sự và phân quyền.");
		}
		return membership;
	}

	private RoleRow requireBusinessRole(String token, UUID businessId, String roleName) {
		return staffRepository.findRoles(token, businessId)
			.stream()
			.filter(r -> roleName.equals(r.name()))
			.findFirst()
			.orElseThrow(() -> ApiException.badRequest("INVALID_ROLE", "Vai trò không hợp lệ trong cơ sở."));
	}

	private List<UUID> validateBranchAssignments(String token, UUID businessId, String roleName, String status,
			List<UUID> requestedBranchIds) {
		if (OWNER.equals(roleName)) {
			return List.of();
		}
		if (!ACTIVE.equals(status)) {
			return List.of();
		}
		if (requestedBranchIds == null || requestedBranchIds.isEmpty()) {
			throw ApiException.badRequest("BRANCH_REQUIRED",
					"Vui lòng chọn ít nhất một chi nhánh cho vai trò này.");
		}

		Set<UUID> validBranchIds = new LinkedHashSet<>();
		for (BranchRow branch : accountRepository.findBranches(token, businessId)) {
			validBranchIds.add(branch.id());
		}

		Set<UUID> deduplicated = new LinkedHashSet<>();
		for (UUID branchId : requestedBranchIds) {
			if (branchId == null || !validBranchIds.contains(branchId)) {
				throw ApiException.badRequest("INVALID_BRANCH",
						"Chi nhánh được gán không tồn tại hoặc không thuộc cơ sở.");
			}
			deduplicated.add(branchId);
		}
		return List.copyOf(deduplicated);
	}

	private static String normalizeRole(String rawRole) {
		String normalized = rawRole == null ? "" : rawRole.trim().toUpperCase(Locale.ROOT);
		if (!ROLE_ORDER.contains(normalized)) {
			throw ApiException.badRequest("INVALID_ROLE", "Vai trò không hợp lệ.");
		}
		return normalized;
	}

	private static int roleOrderIndex(String roleName) {
		int idx = ROLE_ORDER.indexOf(roleName);
		return idx >= 0 ? idx : ROLE_ORDER.size();
	}

	private static StaffMemberResponse toStaffResponse(StaffMembershipRow row) {
		List<UUID> branchIds = new ArrayList<>();
		List<String> branchNames = new ArrayList<>();
		if (row.branchAccess() != null) {
			for (BranchAccessRef ref : row.branchAccess()) {
				if (ref == null || ref.branchId() == null) {
					continue;
				}
				if (ref.branches() != null && ref.branches().deletedAt() != null) {
					continue;
				}
				branchIds.add(ref.branchId());
				if (ref.branches() != null && ref.branches().name() != null) {
					branchNames.add(ref.branches().name());
				}
			}
		}
		String email = row.users() != null ? row.users().email() : null;
		String fullName = row.users() != null ? row.users().fullName() : null;
		return new StaffMemberResponse(row.id(), row.userId(), email, fullName, row.staffCode(), row.roleName(),
				row.status(), List.copyOf(branchIds), List.copyOf(branchNames));
	}

	private static String blankToNull(String value) {
		return value == null || value.isBlank() ? null : value.trim();
	}

	private static Map<String, Object> staffSnapshot(StaffMemberResponse staff) {
		Map<String, Object> data = new LinkedHashMap<>();
		data.put("email", staff.email());
		data.put("staffCode", staff.staffCode());
		data.put("role", staff.role());
		data.put("status", staff.status());
		data.put("branchIds", staff.branchIds());
		return data;
	}

}
