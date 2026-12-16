package com.cxshield.backend.audit;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import com.cxshield.backend.account.AccountRepository;
import com.cxshield.backend.account.AccountRepository.BranchRow;
import com.cxshield.backend.account.AccountRepository.MembershipRow;
import com.cxshield.backend.audit.AuditLogRepository.AuditLogRow;
import com.cxshield.backend.audit.dto.AuditDtos.AuditLogFilter;
import com.cxshield.backend.audit.dto.AuditDtos.AuditLogPageResponse;
import com.cxshield.backend.audit.dto.AuditDtos.AuditLogResponse;
import com.cxshield.backend.common.ApiException;

/**
 * Nghiệp vụ ghi và tra cứu Nhật ký thao tác hệ thống (E24.1 · D5-14).
 */
@Service
public class AuditLogService {

	private static final Logger log = LoggerFactory.getLogger(AuditLogService.class);

	static final String OWNER = "OWNER";
	static final String BRANCH_MANAGER = "BRANCH_MANAGER";
	static final Set<String> ALLOWED_VIEW_ROLES = Set.of(OWNER, BRANCH_MANAGER);
	static final Set<String> VALID_ACTIONS = Set.of("CREATE", "UPDATE", "DELETE", "APPROVE", "REJECT", "LOGIN",
			"EXPORT", "REVOKE");
	static final int DEFAULT_PAGE_SIZE = 20;
	static final int MAX_PAGE_SIZE = 100;
	static final int MAX_EXPORT_ROWS = 5000;

	private static final Set<String> SENSITIVE_KEYS = Set.of("password", "password_hash", "passwordhash", "token",
			"access_token", "accesstoken", "refresh_token", "refreshtoken", "jwt", "secret", "api_key", "apikey",
			"service_role", "servicerole", "service_role_key", "authorization", "cookie");
	private static final DateTimeFormatter EXPORT_TIME_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")
		.withZone(ZoneId.of("Asia/Ho_Chi_Minh"));

	private final AccountRepository accountRepository;
	private final AuditLogRepository auditLogRepository;

	public AuditLogService(AccountRepository accountRepository, AuditLogRepository auditLogRepository) {
		this.accountRepository = accountRepository;
		this.auditLogRepository = auditLogRepository;
	}

	/**
	 * Ghi nhật ký thao tác hệ thống (best-effort sau khi nghiệp vụ chính đã thành công).
	 * Lỗi ghi log được ghi nhận vào server log, không làm hỏng kết quả nghiệp vụ chính.
	 */
	public void record(UUID businessId, UUID actorUserId, String actorRole, String action, String objectType,
			String objectId, UUID branchId, Map<String, Object> beforeData, Map<String, Object> afterData,
			String reason) {
		if (businessId == null) {
			log.warn("Thiếu businessId khi ghi audit log action={} objectType={}", action, objectType);
			return;
		}
		write(businessId, actorUserId, actorRole, action, objectType, objectId, branchId, beforeData, afterData,
				reason);
	}

	/**
	 * Ghi nhật ký thao tác cấp nền tảng — thao tác không thuộc cơ sở nào (tạo cờ tính năng,
	 * đổi giá trị mặc định, ghi đè theo gói). Dòng nhật ký có {@code business_id = null};
	 * RLS của khách hàng không đọc được, chỉ service role và màn vận hành xem được.
	 */
	public void recordPlatform(UUID actorUserId, String actorRole, String action, String objectType, String objectId,
			Map<String, Object> beforeData, Map<String, Object> afterData, String reason) {
		write(null, actorUserId, actorRole, action, objectType, objectId, null, beforeData, afterData, reason);
	}

	private void write(UUID businessId, UUID actorUserId, String actorRole, String action, String objectType,
			String objectId, UUID branchId, Map<String, Object> beforeData, Map<String, Object> afterData,
			String reason) {
		if (actorUserId == null || action == null || objectType == null) {
			log.warn("Thiếu thông tin bắt buộc khi ghi audit log: businessId={}, actorUserId={}, action={}, objectType={}",
					businessId, actorUserId, action, objectType);
			return;
		}
		String normalizedAction = action.trim().toUpperCase(Locale.ROOT);
		if (!VALID_ACTIONS.contains(normalizedAction)) {
			log.warn("Hành động audit log không hợp lệ: {}", action);
			return;
		}

		try {
			Map<String, Object> body = new LinkedHashMap<>();
			body.put("business_id", businessId);
			body.put("actor_user_id", actorUserId);
			body.put("actor_role", actorRole);
			body.put("action", normalizedAction);
			body.put("object_type", objectType.trim().toUpperCase(Locale.ROOT));
			body.put("object_id", objectId);
			body.put("branch_id", branchId);
			body.put("before_data", sanitizeMap(beforeData));
			body.put("after_data", sanitizeMap(afterData));
			body.put("reason", reason);
			auditLogRepository.insertLog(body);
		}
		catch (Exception ex) {
			log.error("Không thể ghi audit log businessId={} action={} objectType={} objectId={}: {}", businessId,
					normalizedAction, objectType, objectId, ex.getMessage(), ex);
		}
	}

	/**
	 * Tự động tra vai trò của người thực hiện rồi ghi nhật ký thao tác (best-effort).
	 */
	public void recordForUser(String token, UUID businessId, UUID actorUserId, String action, String objectType,
			String objectId, UUID branchId, Map<String, Object> beforeData, Map<String, Object> afterData,
			String reason) {
		if (businessId == null || actorUserId == null) {
			return;
		}
		String roleName = resolveActorRole(token, actorUserId, businessId);
		record(businessId, actorUserId, roleName, action, objectType, objectId, branchId, beforeData, afterData,
				reason);
	}

	private String resolveActorRole(String token, UUID actorUserId, UUID businessId) {
		if (token == null || token.isBlank()) {
			return "STAFF";
		}
		try {
			return accountRepository.findActiveMemberships(token, actorUserId).stream()
					.filter(m -> businessId.equals(m.businessId()))
					.map(MembershipRow::roleName)
					.filter(r -> r != null && !r.isBlank())
					.findFirst()
					.orElse("STAFF");
		}
		catch (RuntimeException ex) {
			log.debug("Không tra được vai trò actorUserId={} cho audit log: {}", actorUserId, ex.getMessage());
			return "STAFF";
		}
	}

	/**
	 * Lấy danh sách nhật ký thao tác có phân trang và lọc theo quyền của người dùng.
	 */
	public AuditLogPageResponse listLogs(String token, UUID userId, UUID businessId, AuditLogFilter rawFilter) {
		AccessScope scope = resolveAccessScope(token, userId, businessId, rawFilter);
		AuditLogFilter filter = normalizeFilter(rawFilter, true);

		int offset = filter.page() * filter.size();
		List<AuditLogRow> rows = auditLogRepository.findLogs(token, businessId, filter, scope.allowedBranchIds(),
				scope.ownerAccess(), filter.size() + 1, offset);

		boolean hasMore = rows.size() > filter.size();
		List<AuditLogResponse> items = rows.stream()
			.limit(filter.size())
			.map(AuditLogService::toResponse)
			.toList();
		return new AuditLogPageResponse(items, filter.page(), filter.size(), hasMore);
	}

	/**
	 * Xuất nhật ký thao tác ra file Excel (.xlsx), tối đa 5.000 dòng và ghi log EXPORT sau khi tạo file thành công.
	 */
	public byte[] exportExcel(String token, UUID userId, UUID businessId, AuditLogFilter rawFilter) {
		AccessScope scope = resolveAccessScope(token, userId, businessId, rawFilter);
		// SCRUM-627: luồng xuất Excel dùng MAX_EXPORT_ROWS (5.000), không bị giới hạn MAX_PAGE_SIZE (100) của phân trang.
		AuditLogFilter filter = normalizeFilter(rawFilter, false);

		List<AuditLogRow> rows = auditLogRepository.findLogs(token, businessId, filter, scope.allowedBranchIds(),
				scope.ownerAccess(), MAX_EXPORT_ROWS + 1, 0);

		if (rows.size() > MAX_EXPORT_ROWS) {
			throw ApiException.badRequest("EXPORT_LIMIT_EXCEEDED",
					"Số lượng bản ghi vượt quá giới hạn 5.000 dòng. Vui lòng thu hẹp bộ lọc.");
		}

		byte[] workbookBytes = buildWorkbook(rows);

		record(businessId, userId, scope.roleName(), "EXPORT", "AUDIT_LOG", null, filter.branchId(), null,
				Map.of("exportedCount", rows.size()), "Xuất nhật ký thao tác hệ thống (.xlsx)");

		return workbookBytes;
	}

	private AccessScope resolveAccessScope(String token, UUID userId, UUID businessId, AuditLogFilter filter) {
		MembershipRow membership = accountRepository.findActiveMemberships(token, userId)
			.stream()
			.filter(m -> businessId.equals(m.businessId()))
			.findFirst()
			.orElseThrow(() -> ApiException.notFound("BUSINESS_NOT_FOUND", "Không tìm thấy cơ sở."));

		String roleName = membership.roleName();
		if (roleName == null || !ALLOWED_VIEW_ROLES.contains(roleName)) {
			throw ApiException.forbidden("Chỉ Chủ cơ sở hoặc Quản lý chi nhánh được xem nhật ký thao tác.");
		}

		if (filter != null && filter.from() != null && filter.to() != null && filter.from().isAfter(filter.to())) {
			throw ApiException.badRequest("INVALID_DATE_RANGE", "Thời gian bắt đầu không được lớn hơn thời gian kết thúc.");
		}

		if (OWNER.equals(roleName)) {
			return new AccessScope(roleName, true, Set.of());
		}

		Set<UUID> allowedBranchIds = new LinkedHashSet<>();
		for (BranchRow branch : accountRepository.findBranches(token, businessId)) {
			allowedBranchIds.add(branch.id());
		}

		if (filter != null && filter.branchId() != null && !allowedBranchIds.contains(filter.branchId())) {
			throw ApiException.forbidden("Bạn không có quyền xem nhật ký của chi nhánh này.");
		}

		return new AccessScope(roleName, false, Set.copyOf(allowedBranchIds));
	}

	private static AuditLogFilter normalizeFilter(AuditLogFilter raw, boolean enforcePageSize) {
		if (raw == null) {
			return new AuditLogFilter(null, null, null, null, null, null, null, 0, DEFAULT_PAGE_SIZE);
		}
		if (raw.page() < 0) {
			throw ApiException.badRequest("INVALID_PAGE", "Số trang phải lớn hơn hoặc bằng 0.");
		}
		int size = raw.size() <= 0 ? DEFAULT_PAGE_SIZE : raw.size();
		if (enforcePageSize && size > MAX_PAGE_SIZE) {
			throw ApiException.badRequest("INVALID_PAGE_SIZE", "Kích thước trang tối đa là " + MAX_PAGE_SIZE + ".");
		}
		if (!enforcePageSize && size > MAX_EXPORT_ROWS) {
			size = MAX_EXPORT_ROWS;
		}
		String action = raw.action() == null || raw.action().isBlank() ? null
				: raw.action().trim().toUpperCase(Locale.ROOT);
		if (action != null && !VALID_ACTIONS.contains(action)) {
			throw ApiException.badRequest("INVALID_ACTION", "Loại hành động lọc không hợp lệ.");
		}
		String objectType = raw.objectType() == null || raw.objectType().isBlank() ? null
				: raw.objectType().trim().toUpperCase(Locale.ROOT);
		return new AuditLogFilter(action, objectType, raw.branchId(), raw.actorUserId(), raw.from(), raw.to(), raw.q(),
				raw.page(), size);
	}

	private static byte[] buildWorkbook(List<AuditLogRow> rows) {
		try (XSSFWorkbook workbook = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
			Sheet sheet = workbook.createSheet("AuditLogs");
			String[] headers = { "Thời gian", "Người thực hiện", "Vai trò", "Hành động", "Đối tượng", "Mã đối tượng",
					"Chi nhánh", "Lý do", "Dữ liệu trước", "Dữ liệu sau" };
			Row headerRow = sheet.createRow(0);
			for (int i = 0; i < headers.length; i++) {
				headerRow.createCell(i).setCellValue(headers[i]);
			}

			int rowIdx = 1;
			for (AuditLogRow item : rows) {
				Row row = sheet.createRow(rowIdx++);
				String actor = item.users() != null && item.users().fullName() != null
						? item.users().fullName() + " (" + item.users().email() + ")"
						: (item.users() != null && item.users().email() != null ? item.users().email()
								: (item.actorUserId() != null ? item.actorUserId().toString() : ""));
				String branchName = item.branches() != null && item.branches().name() != null ? item.branches().name()
						: (item.branchId() != null ? item.branchId().toString() : "Toàn cơ sở");

				row.createCell(0).setCellValue(item.createdAt() != null ? EXPORT_TIME_FORMAT.format(item.createdAt()) : "");
				row.createCell(1).setCellValue(escapeExcelFormula(actor));
				row.createCell(2).setCellValue(escapeExcelFormula(item.actorRole()));
				row.createCell(3).setCellValue(escapeExcelFormula(item.action()));
				row.createCell(4).setCellValue(escapeExcelFormula(item.objectType()));
				row.createCell(5).setCellValue(escapeExcelFormula(item.objectId()));
				row.createCell(6).setCellValue(escapeExcelFormula(branchName));
				row.createCell(7).setCellValue(escapeExcelFormula(item.reason()));
				row.createCell(8).setCellValue(escapeExcelFormula(formatSanitizedJson(item.beforeData())));
				row.createCell(9).setCellValue(escapeExcelFormula(formatSanitizedJson(item.afterData())));
			}

			workbook.write(out);
			return out.toByteArray();
		}
		catch (IOException ex) {
			throw new IllegalStateException("Không thể tạo file Excel nhật ký thao tác.", ex);
		}
	}

	static String escapeExcelFormula(String value) {
		if (value == null || value.isEmpty()) {
			return "";
		}
		char first = value.charAt(0);
		if (first == '=' || first == '+' || first == '-' || first == '@' || first == '\t' || first == '\r') {
			return "'" + value;
		}
		return value;
	}

	private static String formatSanitizedJson(Map<String, Object> data) {
		Map<String, Object> sanitized = sanitizeMap(data);
		return sanitized == null || sanitized.isEmpty() ? "" : sanitized.toString();
	}

	static Map<String, Object> sanitizeMap(Map<String, Object> input) {
		if (input == null) {
			return null;
		}
		Map<String, Object> result = new LinkedHashMap<>();
		for (Map.Entry<String, Object> entry : input.entrySet()) {
			String key = entry.getKey();
			if (key == null) {
				continue;
			}
			if (isSensitiveKey(key)) {
				result.put(key, "[REDACTED]");
			}
			else {
				result.put(key, sanitizeValue(entry.getValue()));
			}
		}
		return result;
	}

	@SuppressWarnings("unchecked")
	private static Object sanitizeValue(Object value) {
		if (value instanceof Map<?, ?> map) {
			Map<String, Object> nested = new LinkedHashMap<>();
			map.forEach((k, v) -> {
				if (k != null) {
					nested.put(k.toString(), v);
				}
			});
			return sanitizeMap(nested);
		}
		if (value instanceof List<?> list) {
			List<Object> sanitizedList = new ArrayList<>(list.size());
			for (Object item : list) {
				sanitizedList.add(sanitizeValue(item));
			}
			return sanitizedList;
		}
		return value;
	}

	private static boolean isSensitiveKey(String key) {
		String normalized = key.trim().toLowerCase(Locale.ROOT);
		if (SENSITIVE_KEYS.contains(normalized)) {
			return true;
		}
		return normalized.contains("password") || normalized.contains("secret") || normalized.contains("token");
	}

	private static AuditLogResponse toResponse(AuditLogRow row) {
		String actorEmail = row.users() != null ? row.users().email() : null;
		String actorFullName = row.users() != null ? row.users().fullName() : null;
		String branchName = row.branches() != null ? row.branches().name() : null;
		return new AuditLogResponse(row.id(), row.businessId(), row.actorUserId(), actorEmail, actorFullName,
				row.actorRole(), row.action(), row.objectType(), row.objectId(), sanitizeMap(row.beforeData()),
				sanitizeMap(row.afterData()), row.branchId(), branchName, row.reason(), row.createdAt());
	}

	private record AccessScope(String roleName, boolean ownerAccess, Set<UUID> allowedBranchIds) {
	}

}
