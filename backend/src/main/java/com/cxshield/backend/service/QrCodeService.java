package com.cxshield.backend.service;

import com.cxshield.backend.account.AccountRepository;
import com.cxshield.backend.account.AccountRepository.MembershipRow;
import com.cxshield.backend.audit.AuditLogService;
import com.cxshield.backend.common.ApiException;
import com.cxshield.backend.db.Db;
import com.cxshield.backend.dto.QrCodeRequestDto;
import com.cxshield.backend.dto.QrCodeResponseDto;
import com.cxshield.backend.entity.Branch;
import com.cxshield.backend.entity.QrCode;
import com.cxshield.backend.repository.BranchRepository;
import com.cxshield.backend.repository.QrCodeRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

@Service
public class QrCodeService {

    private static final Set<String> ALLOWED_TYPES = Set.of("TABLE", "AREA", "STAFF", "SHIFT", "DEPARTMENT", "COUNTER");
    private static final Set<String> MANAGER_ROLES = Set.of("OWNER", "BRANCH_MANAGER");
    private final QrCodeRepository qrCodeRepository;
    private final BranchRepository branchRepository;
    private final AccountRepository accountRepository;
    private final Db db;
    private final boolean strictValidation;

    @Autowired(required = false)
    private AuditLogService auditLogService;

    public QrCodeService(QrCodeRepository qrCodeRepository) {
        this(qrCodeRepository, null, null, null, true);
    }

    public QrCodeService(QrCodeRepository qrCodeRepository, boolean strictValidation) {
        this(qrCodeRepository, null, null, null, strictValidation);
    }

    @Autowired
    public QrCodeService(
            QrCodeRepository qrCodeRepository,
            @Autowired(required = false) BranchRepository branchRepository,
            @Autowired(required = false) AccountRepository accountRepository,
            @Autowired(required = false) Db db) {
        this(qrCodeRepository, branchRepository, accountRepository, db, true);
    }

    public QrCodeService(
            QrCodeRepository qrCodeRepository,
            BranchRepository branchRepository,
            AccountRepository accountRepository,
            Db db,
            boolean strictValidation) {
        this.qrCodeRepository = qrCodeRepository;
        this.branchRepository = branchRepository;
        this.accountRepository = accountRepository;
        this.db = db;
        this.strictValidation = strictValidation;
    }

    public List<QrCodeResponseDto> getQrCodes(Jwt jwt, UUID branchId, String type, String status, String keyword) {
        List<QrCode> list;
        if (branchId != null) {
            authorizeBranchAccess(jwt, branchId);
            list = qrCodeRepository.findByBranchIdAndType(branchId, type);
        } else if (accountRepository == null) {
            list = qrCodeRepository.findByBranchIdAndType(null, type);
        } else {
            Set<UUID> allowedBranchIds = resolveAccessibleBranchIds(jwt);
            if (allowedBranchIds.isEmpty()) {
                return List.of();
            }
            list = allowedBranchIds.stream()
                    .flatMap(bid -> qrCodeRepository.findByBranchIdAndType(bid, type).stream())
                    .toList();
        }
        return list.stream()
                .filter(q -> status == null || status.isBlank() || status.equalsIgnoreCase(q.getStatus()))
                .filter(q -> {
                    if (keyword == null || keyword.isBlank()) return true;
                    String kw = keyword.trim().toLowerCase();
                    return (q.getName() != null && q.getName().toLowerCase().contains(kw))
                            || (q.getCode() != null && q.getCode().toLowerCase().contains(kw));
                })
                .map(this::toDto)
                .toList();
    }

    public QrCodeResponseDto getQrCodeById(Jwt jwt, UUID id) {
        QrCode qr = findOrThrow(id);
        authorizeBranchAccess(jwt, qr.getBranchId());
        return toDto(qr);
    }

    public QrCodeResponseDto createQrCode(Jwt jwt, QrCodeRequestDto request) {
        if (request.branchId() == null) {
            throw new IllegalArgumentException("Chi nhánh không được để trống");
        }
        authorizeBranchAccess(jwt, request.branchId());

        String type = normalizeType(request.type());
        if (strictValidation) {
            validateTargetFields(request.branchId(), type, request.name(), request.membershipId(), request.shiftId());
        }

        String name = resolveName(type, request.name());
        String code = (request.code() == null || request.code().isBlank())
                ? generateUniqueCode(request.branchId(), type)
                : request.code().trim().toUpperCase();

        if (strictValidation && qrCodeRepository.existsByBranchAndCode(request.branchId(), code, null)) {
            throw new ApiException(HttpStatus.CONFLICT, "QR_CODE_DUPLICATE", "Mã QR '" + code + "' đã tồn tại trong chi nhánh");
        }

        String status = (request.status() != null && !request.status().isBlank())
                ? request.status().trim().toUpperCase()
                : "ACTIVE";

        if (strictValidation && "ACTIVE".equals(status) && qrCodeRepository.existsActiveTarget(
                request.branchId(), type, QrCodeRepository.normalizeName(name),
                request.membershipId(), request.shiftId(), null)) {
            throw new ApiException(HttpStatus.CONFLICT, "QR_TARGET_ALREADY_ACTIVE",
                    "Đối tượng này đã có một mã QR đang hoạt động trong chi nhánh");
        }

        QrCode qrCode = new QrCode(
                UUID.randomUUID(),
                request.branchId(),
                code,
                type,
                name,
                status
        );
        qrCode.setMembershipId(request.membershipId());
        qrCode.setShiftId(request.shiftId());

        QrCode saved = qrCodeRepository.save(qrCode);
        recordQrAudit(jwt, saved.getBranchId(), "CREATE", saved.getId().toString(), null,
                Map.of("code", saved.getCode(), "type", saved.getType(), "name", saved.getName(),
                        "status", saved.getStatus()),
                "Tạo mã QR mới");
        return toDto(saved);
    }

    public QrCodeResponseDto updateQrCode(Jwt jwt, UUID id, QrCodeRequestDto request) {
        QrCode existing = findOrThrow(id);
        authorizeBranchAccess(jwt, existing.getBranchId());

        if (request.branchId() != null && !request.branchId().equals(existing.getBranchId())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "BRANCH_CHANGE_NOT_ALLOWED",
                    "Không được phép thay đổi chi nhánh của mã QR");
        }

        String type = existing.getType();
        if (request.type() != null && !request.type().isBlank() && !request.type().trim().equalsIgnoreCase(type)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "TYPE_CHANGE_NOT_ALLOWED",
                    "Không được phép thay đổi loại đối tượng của mã QR");
        }

        String name = (request.name() != null && !request.name().isBlank())
                ? request.name().trim()
                : existing.getName();

        UUID membershipId = request.membershipId() != null ? request.membershipId() : existing.getMembershipId();
        UUID shiftId = request.shiftId() != null ? request.shiftId() : existing.getShiftId();
        validateTargetFields(existing.getBranchId(), type, name, membershipId, shiftId);

        if ("ACTIVE".equalsIgnoreCase(existing.getStatus()) && qrCodeRepository.existsActiveTarget(
                existing.getBranchId(), type, QrCodeRepository.normalizeName(name),
                membershipId, shiftId, existing.getId())) {
            throw new ApiException(HttpStatus.CONFLICT, "QR_TARGET_ALREADY_ACTIVE",
                    "Đối tượng này đã có một mã QR đang hoạt động trong chi nhánh");
        }

        Map<String, Object> before = Map.of("name", existing.getName(), "status", existing.getStatus());
        existing.setName(name);
        existing.setMembershipId(membershipId);
        existing.setShiftId(shiftId);
        existing.setUpdatedAt(Instant.now());

        QrCode saved = qrCodeRepository.save(existing);
        recordQrAudit(jwt, saved.getBranchId(), "UPDATE", saved.getId().toString(), before,
                Map.of("name", saved.getName(), "status", saved.getStatus()), "Cập nhật thông tin mã QR");
        return toDto(saved);
    }

    public QrCodeResponseDto updateStatus(Jwt jwt, UUID id, String status) {
        return applyStatus(jwt, id, status, "UPDATE", "Cập nhật trạng thái mã QR");
    }

    private QrCodeResponseDto applyStatus(Jwt jwt, UUID id, String status, String auditAction, String reason) {
        QrCode existing = findOrThrow(id);
        authorizeBranchAccess(jwt, existing.getBranchId());

        if (status == null || (!"ACTIVE".equalsIgnoreCase(status.trim()) && !"INACTIVE".equalsIgnoreCase(status.trim()))) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_STATUS", "Trạng thái phải là ACTIVE hoặc INACTIVE");
        }

        String normalizedStatus = status.trim().toUpperCase();
        if ("ACTIVE".equals(normalizedStatus) && qrCodeRepository.existsActiveTarget(
                existing.getBranchId(), existing.getType(), QrCodeRepository.normalizeName(existing.getName()),
                existing.getMembershipId(), existing.getShiftId(), existing.getId())) {
            throw new ApiException(HttpStatus.CONFLICT, "QR_TARGET_ALREADY_ACTIVE",
                    "Đối tượng này đã có một mã QR đang hoạt động trong chi nhánh");
        }

        String previousStatus = existing.getStatus();
        existing.setStatus(normalizedStatus);
        existing.setUpdatedAt(Instant.now());
        QrCode saved = qrCodeRepository.save(existing);
        recordQrAudit(jwt, saved.getBranchId(), auditAction, saved.getId().toString(),
                Map.of("code", saved.getCode(), "status", previousStatus),
                Map.of("code", saved.getCode(), "status", saved.getStatus()), reason);
        return toDto(saved);
    }

    public QrCodeResponseDto regenerateQrCode(Jwt jwt, UUID id) {
        QrCode oldQr = findOrThrow(id);
        authorizeBranchAccess(jwt, oldQr.getBranchId());

        if (!"ACTIVE".equalsIgnoreCase(oldQr.getStatus())) {
            throw new ApiException(HttpStatus.CONFLICT, "QR_ALREADY_INACTIVE",
                    "Chỉ có thể tái tạo mã QR đang hoạt động");
        }

        String newCode = generateUniqueCode(oldQr.getBranchId(), oldQr.getType());
        String previousStatus = oldQr.getStatus();

        // 1. Deactivate old QR first so there are never two ACTIVE QRs for the same target
        oldQr.setStatus("INACTIVE");
        oldQr.setUpdatedAt(Instant.now());
        qrCodeRepository.save(oldQr);

        try {
            QrCode newQr = new QrCode(
                    UUID.randomUUID(),
                    oldQr.getBranchId(),
                    newCode,
                    oldQr.getType(),
                    oldQr.getName(),
                    "ACTIVE"
            );
            newQr.setMembershipId(oldQr.getMembershipId());
            newQr.setShiftId(oldQr.getShiftId());
            return toDto(qrCodeRepository.save(newQr));
        } catch (RuntimeException ex) {
            // Compensating rollback only if no other ACTIVE QR exists for this target
            if (!qrCodeRepository.existsActiveTarget(
                    oldQr.getBranchId(), oldQr.getType(), QrCodeRepository.normalizeName(oldQr.getName()),
                    oldQr.getMembershipId(), oldQr.getShiftId(), oldQr.getId())) {
                oldQr.setStatus(previousStatus);
                oldQr.setUpdatedAt(Instant.now());
                qrCodeRepository.save(oldQr);
            }
            throw ex;
        }
    }

    public QrCodeResponseDto deleteQrCode(Jwt jwt, UUID id) {
        return applyStatus(jwt, id, "INACTIVE", "DELETE", "Xóa (ngưng kích hoạt) mã QR");
    }

    private void recordQrAudit(Jwt jwt, UUID branchId, String action, String objectId,
            Map<String, Object> beforeData, Map<String, Object> afterData, String reason) {
        if (auditLogService == null || jwt == null || jwt.getSubject() == null || branchId == null) {
            return;
        }
        UUID businessId = null;
        if (branchRepository != null) {
            businessId = branchRepository.findById(branchId).map(Branch::getBusinessId).orElse(null);
        }
        if (businessId == null && accountRepository != null) {
            businessId = accountRepository.findBranch(jwt.getTokenValue(), branchId)
                    .map(AccountRepository.BranchRow::businessId)
                    .orElse(null);
        }
        if (businessId != null) {
            auditLogService.recordForUser(jwt.getTokenValue(), businessId, UUID.fromString(jwt.getSubject()),
                    action, "QR_CODE", objectId, branchId, beforeData, afterData, reason);
        }
    }

    public QrCodeResponseDto ensureDefaultQrCode(Jwt jwt, UUID branchId) {
        authorizeBranchAccess(jwt, branchId);
        List<QrCode> existing = qrCodeRepository.findByBranchId(branchId);
        if (!existing.isEmpty()) {
            return toDto(existing.getFirst());
        }

        QrCode defaultQr = new QrCode(
                UUID.randomUUID(),
                branchId,
                defaultCodeForBranch(branchId),
                "TABLE",
                "Bàn 04 (Mặc định)",
                "ACTIVE"
        );
        return toDto(qrCodeRepository.save(defaultQr));
    }

    public static String defaultCodeForBranch(UUID branchId) {
        return "MC-" + branchId.toString().replace("-", "").substring(0, 8).toUpperCase();
    }

    private QrCode findOrThrow(UUID id) {
        return qrCodeRepository.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "QR_NOT_FOUND", "Không tìm thấy mã QR"));
    }

    private String normalizeType(String rawType) {
        String type = (rawType != null && !rawType.isBlank()) ? rawType.trim().toUpperCase() : "COUNTER";
        if (!ALLOWED_TYPES.contains(type)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_QR_TYPE", "Loại QR không hợp lệ: " + type);
        }
        return type;
    }

    private String resolveName(String type, String rawName) {
        if (rawName != null && !rawName.isBlank()) {
            return rawName.trim();
        }
        return switch (type) {
            case "TABLE" -> "Bàn mới";
            case "AREA" -> "Khu vực mới";
            case "DEPARTMENT" -> "Bộ phận mới";
            case "STAFF" -> "Nhân viên";
            case "SHIFT" -> "Ca trực";
            default -> "Quầy thu ngân";
        };
    }

    private void validateTargetFields(UUID branchId, String type, String name, UUID membershipId, UUID shiftId) {
        switch (type) {
            case "STAFF" -> {
                if (membershipId == null) {
                    throw new ApiException(HttpStatus.BAD_REQUEST, "MISSING_MEMBERSHIP", "QR nhân viên phải chọn nhân viên");
                }
                if (shiftId != null) {
                    throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_TARGET_COMBINATION", "QR nhân viên không được gắn ca trực");
                }
                validateMembershipInBranch(branchId, membershipId);
            }
            case "SHIFT" -> {
                if (shiftId == null) {
                    throw new ApiException(HttpStatus.BAD_REQUEST, "MISSING_SHIFT", "QR ca trực phải chọn ca trực");
                }
                if (membershipId != null) {
                    throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_TARGET_COMBINATION", "QR ca trực không được gắn nhân viên");
                }
                validateShiftInBranch(branchId, shiftId);
            }
            default -> {
                if (membershipId != null || shiftId != null) {
                    throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_TARGET_COMBINATION",
                            "Loại QR " + type + " không được gắn nhân viên hoặc ca trực");
                }
                if (name == null || name.isBlank()) {
                    throw new ApiException(HttpStatus.BAD_REQUEST, "MISSING_NAME", "Tên đối tượng QR không được để trống");
                }
            }
        }
    }

    private void validateMembershipInBranch(UUID branchId, UUID membershipId) {
        if (db == null) return;
        List<Map<String, Object>> rows = rows("select status, deleted_at, business_id from memberships where id = ?",
                membershipId);
        if (rows.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "MEMBERSHIP_NOT_FOUND", "Nhân viên không tồn tại");
        }
        Map<String, Object> m = rows.getFirst();
        if (!"ACTIVE".equalsIgnoreCase(String.valueOf(m.get("status"))) || m.get("deleted_at") != null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "MEMBERSHIP_INACTIVE", "Nhân viên đã ngừng hoạt động");
        }
        if (branchRepository != null) {
            Branch branch = branchRepository.findById(branchId).orElse(null);
            if (branch != null && m.get("business_id") != null
                    && !branch.getBusinessId().toString().equals(String.valueOf(m.get("business_id")))) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "MEMBERSHIP_WRONG_BUSINESS",
                        "Nhân viên không thuộc doanh nghiệp của chi nhánh này");
            }
        }
    }

    private void validateShiftInBranch(UUID branchId, UUID shiftId) {
        if (db == null) return;
        List<Map<String, Object>> rows = rows("select branch_id from shifts where id = ?", shiftId);
        if (rows.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "SHIFT_NOT_FOUND", "Ca trực không tồn tại");
        }
        Map<String, Object> s = rows.getFirst();
        if (s.get("branch_id") != null && !branchId.toString().equals(String.valueOf(s.get("branch_id")))) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "SHIFT_WRONG_BRANCH",
                    "Ca trực không thuộc chi nhánh này");
        }
    }

    private void authorizeBranchAccess(Jwt jwt, UUID branchId) {
        if (accountRepository == null) {
            return; // Unit test mode without security/account repository
        }
        if (jwt == null || jwt.getSubject() == null) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Yêu cầu đăng nhập");
        }
        UUID userId = UUID.fromString(jwt.getSubject());
        List<MembershipRow> memberships = accountRepository.findActiveMemberships(jwt.getTokenValue(), userId);

        UUID businessId = null;
        if (branchRepository != null) {
            Branch branch = branchRepository.findById(branchId)
                    .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "BRANCH_NOT_FOUND", "Không tìm thấy chi nhánh"));
            businessId = branch.getBusinessId();
        }

        UUID finalBusinessId = businessId;
        MembershipRow matched = memberships.stream()
                .filter(m -> finalBusinessId == null || finalBusinessId.equals(m.businessId()))
                .filter(m -> m.roleName() != null && MANAGER_ROLES.contains(m.roleName().toUpperCase()))
                .findFirst()
                .orElseThrow(() -> new ApiException(HttpStatus.FORBIDDEN, "FORBIDDEN",
                        "Chỉ Chủ cơ sở hoặc Quản lý chi nhánh mới có quyền quản lý mã QR"));

        if (matched == null) {
            throw new ApiException(HttpStatus.FORBIDDEN, "FORBIDDEN", "Không có quyền truy cập");
        }
        if ("BRANCH_MANAGER".equalsIgnoreCase(matched.roleName()) && db != null) {
            List<Map<String, Object>> access = rows(
                    "select id from branch_access where membership_id = ? and branch_id = ?", matched.id(), branchId);
            if (access.isEmpty()) {
                throw new ApiException(HttpStatus.FORBIDDEN, "FORBIDDEN",
                        "Quản lý chi nhánh chỉ được thao tác trên chi nhánh được phân công");
            }
        }
    }

    @SuppressWarnings({ "unchecked", "rawtypes" })
    private List<Map<String, Object>> rows(String sql, Object... args) {
        return (List) db.list(db.service(), Map.class, sql, args);
    }

    private Set<UUID> resolveAccessibleBranchIds(Jwt jwt) {
        if (jwt == null || jwt.getSubject() == null) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Yêu cầu đăng nhập");
        }
        UUID userId = UUID.fromString(jwt.getSubject());
        List<MembershipRow> managerMemberships = accountRepository.findActiveMemberships(jwt.getTokenValue(), userId)
                .stream()
                .filter(m -> m.roleName() != null && MANAGER_ROLES.contains(m.roleName().toUpperCase()))
                .toList();
        if (managerMemberships.isEmpty()) {
            throw new ApiException(HttpStatus.FORBIDDEN, "FORBIDDEN",
                    "Chỉ Chủ cơ sở hoặc Quản lý chi nhánh mới có quyền quản lý mã QR");
        }
        Set<UUID> branchIds = new LinkedHashSet<>();
        for (MembershipRow membership : managerMemberships) {
            if (membership.businessId() == null) {
                continue;
            }
            List<UUID> businessBranchIds = accountRepository.findBranches(jwt.getTokenValue(), membership.businessId())
                    .stream()
                    .map(AccountRepository.BranchRow::id)
                    .filter(Objects::nonNull)
                    .toList();
            if ("BRANCH_MANAGER".equalsIgnoreCase(membership.roleName()) && db != null) {
                Set<UUID> businessBranchSet = Set.copyOf(businessBranchIds);
                List<Map<String, Object>> accessRows = rows(
                        "select branch_id from branch_access where membership_id = ?", membership.id());
                for (Map<String, Object> row : accessRows) {
                    Object rawBranchId = row.get("branch_id");
                    if (rawBranchId != null) {
                        UUID assignedId = UUID.fromString(String.valueOf(rawBranchId));
                        if (businessBranchSet.isEmpty() || businessBranchSet.contains(assignedId)) {
                            branchIds.add(assignedId);
                        }
                    }
                }
            } else {
                branchIds.addAll(businessBranchIds);
            }
        }
        return branchIds;
    }

    private String generateUniqueCode(UUID branchId, String type) {
        String prefix = switch (type.toUpperCase()) {
            case "TABLE" -> "MC-BAN";
            case "AREA" -> "MC-KHU";
            case "STAFF" -> "MC-NV";
            case "SHIFT" -> "MC-CA";
            case "DEPARTMENT" -> "MC-BP";
            default -> "MC-QUAY";
        };
        for (int i = 0; i < 20; i++) {
            int suffix = 100 + (int) (Math.random() * 900);
            String candidate = prefix + suffix;
            if (!qrCodeRepository.existsByBranchAndCode(branchId, candidate, null)) {
                return candidate;
            }
        }
        return prefix + UUID.randomUUID().toString().substring(0, 4).toUpperCase();
    }

    private QrCodeResponseDto toDto(QrCode qr) {
        String targetUrl = "https://cxshield.vn/survey?qr=" + qr.getCode();
        return new QrCodeResponseDto(
                qr.getId(),
                qr.getBranchId(),
                qr.getCode(),
                qr.getType(),
                qr.getName(),
                qr.getShiftId(),
                qr.getMembershipId(),
                qr.getStatus() != null ? qr.getStatus() : "ACTIVE",
                targetUrl,
                qr.getCreatedAt() != null ? qr.getCreatedAt() : Instant.now(),
                qr.getUpdatedAt() != null ? qr.getUpdatedAt() : Instant.now()
        );
    }
}
