package com.cxshield.backend.shift;

import java.time.Instant;
import java.time.LocalTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import com.cxshield.backend.audit.AuditLogService;
import com.cxshield.backend.common.ApiException;
import com.cxshield.backend.common.BranchAccessGuard;
import com.cxshield.backend.shift.ShiftRepository.ShiftRow;

/**
 * Quản lý ca làm việc của chi nhánh (dùng cho báo cáo theo ca E10.3 và bảng đua top ca E11.2).
 * Mọi thành viên xem được; chỉ Chủ cơ sở / Quản lý chi nhánh thêm, sửa, xoá. Các ca trong một chi nhánh
 * không được chồng giờ để giao dịch và lượt đánh giá gán đúng một ca.
 */
@Service
public class ShiftService {

	static final String DENIED = "Chỉ Chủ cơ sở hoặc Quản lý chi nhánh được thiết lập ca làm việc.";
	static final int MAX_SHIFTS = 12;

	private final BranchAccessGuard guard;
	private final ShiftRepository repository;
	private final AuditLogService auditLogService;

	@Autowired
	public ShiftService(BranchAccessGuard guard, ShiftRepository repository,
			@Autowired(required = false) AuditLogService auditLogService) {
		this.guard = guard;
		this.repository = repository;
		this.auditLogService = auditLogService;
	}

	public record ShiftRequest(String name, String startTime, String endTime) {
	}

	public record ShiftResponse(UUID id, UUID branchId, String name, String startTime, String endTime,
			boolean overnight) {

		static ShiftResponse of(ShiftRow row) {
			LocalTime s = ShiftMatcher.parse(row.startTime());
			LocalTime e = ShiftMatcher.parse(row.endTime());
			return new ShiftResponse(row.id(), row.branchId(), row.name(), row.startTime(), row.endTime(),
					s != null && e != null && e.isBefore(s));
		}
	}

	public List<ShiftResponse> list(String token, UUID userId, UUID businessId, UUID branchId) {
		guard.requireMember(token, userId, businessId, branchId);
		return repository.findByBranch(branchId).stream().map(ShiftResponse::of).toList();
	}

	public ShiftResponse create(String token, UUID userId, UUID businessId, UUID branchId, ShiftRequest request) {
		guard.requireManager(token, userId, businessId, branchId, DENIED);
		Map<String, Object> values = validate(request, branchId, null);
		if (repository.findByBranch(branchId).size() >= MAX_SHIFTS) {
			throw ApiException.badRequest("SHIFT_LIMIT", "Mỗi chi nhánh tối đa " + MAX_SHIFTS + " ca.");
		}
		values.put("branch_id", branchId);
		ShiftRow saved = repository.insert(values)
			.orElseThrow(() -> ApiException.badRequest("SHIFT_NOT_SAVED", "Không lưu được ca làm việc."));
		audit(token, businessId, userId, "SHIFT_CREATED", saved.id(), null, values);
		return ShiftResponse.of(saved);
	}

	public ShiftResponse update(String token, UUID userId, UUID businessId, UUID branchId, UUID shiftId,
			ShiftRequest request) {
		guard.requireManager(token, userId, businessId, branchId, DENIED);
		ShiftRow existing = require(branchId, shiftId);
		Map<String, Object> values = validate(request, branchId, shiftId);
		values.put("updated_at", Instant.now());
		repository.update(branchId, shiftId, values);
		audit(token, businessId, userId, "SHIFT_UPDATED", shiftId,
				Map.of("name", existing.name(), "start_time", existing.startTime(), "end_time", existing.endTime()),
				values);
		return ShiftResponse.of(require(branchId, shiftId));
	}

	public void delete(String token, UUID userId, UUID businessId, UUID branchId, UUID shiftId) {
		guard.requireManager(token, userId, businessId, branchId, DENIED);
		ShiftRow existing = require(branchId, shiftId);
		repository.delete(branchId, shiftId);
		audit(token, businessId, userId, "SHIFT_DELETED", shiftId,
				Map.of("name", existing.name(), "start_time", existing.startTime(), "end_time", existing.endTime()),
				null);
	}

	private ShiftRow require(UUID branchId, UUID shiftId) {
		return repository.findById(branchId, shiftId)
			.orElseThrow(() -> ApiException.notFound("SHIFT_NOT_FOUND", "Không tìm thấy ca làm việc."));
	}

	Map<String, Object> validate(ShiftRequest request, UUID branchId, UUID selfId) {
		if (request == null) {
			throw ApiException.badRequest("SHIFT_INVALID", "Thiếu thông tin ca làm việc.");
		}
		String name = request.name() == null ? "" : request.name().trim();
		if (name.isEmpty() || name.length() > 60) {
			throw ApiException.badRequest("SHIFT_NAME_INVALID", "Tên ca bắt buộc và tối đa 60 ký tự.");
		}
		LocalTime start = ShiftMatcher.parse(request.startTime());
		LocalTime end = ShiftMatcher.parse(request.endTime());
		if (start == null || end == null) {
			throw ApiException.badRequest("SHIFT_TIME_INVALID", "Giờ bắt đầu / kết thúc phải có dạng HH:mm, ví dụ 06:00.");
		}
		if (start.equals(end)) {
			throw ApiException.badRequest("SHIFT_TIME_INVALID", "Giờ bắt đầu và giờ kết thúc không được trùng nhau.");
		}
		String startText = format(start);
		String endText = format(end);
		for (ShiftRow other : repository.findByBranch(branchId)) {
			if (other.id().equals(selfId)) {
				continue;
			}
			if (other.name().equalsIgnoreCase(name)) {
				throw ApiException.conflict("SHIFT_NAME_DUPLICATE", "Chi nhánh đã có ca tên \"" + name + "\".");
			}
			if (ShiftMatcher.overlaps(startText, endText, other.startTime(), other.endTime())) {
				throw ApiException.conflict("SHIFT_OVERLAP", "Ca bị chồng giờ với ca \"" + other.name() + "\" ("
						+ other.startTime() + "–" + other.endTime() + ").");
			}
		}
		Map<String, Object> values = new LinkedHashMap<>();
		values.put("name", name);
		values.put("start_time", startText);
		values.put("end_time", endText);
		return values;
	}

	private static String format(LocalTime time) {
		return String.format("%02d:%02d", time.getHour(), time.getMinute());
	}

	private void audit(String token, UUID businessId, UUID userId, String action, UUID shiftId,
			Map<String, Object> before, Map<String, Object> after) {
		if (auditLogService == null) {
			return;
		}
		try {
			auditLogService.recordForUser(token, businessId, userId, action, "SHIFT", shiftId.toString(), null, before,
					after, null);
		}
		catch (RuntimeException ignored) {
			// Không chặn thao tác chính khi ghi nhật ký lỗi.
		}
	}

}
