package com.cxshield.backend.shift;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Repository;

import com.cxshield.backend.db.Db;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Ca làm việc của chi nhánh (bảng shifts). Dịch vụ đã kiểm quyền trước khi gọi, nên dùng phiên service
 * và luôn lọc theo chi nhánh.
 */
@Repository
public class ShiftRepository {

	private static final String SELECT = """
			select id, branch_id, name, start_time, end_time, on_duty_manager_id, created_at
			from shifts
			""";

	private final Db db;

	public ShiftRepository(Db db) {
		this.db = db;
	}

	public List<ShiftRow> findByBranch(UUID branchId) {
		return db.list(db.service(), ShiftRow.class, SELECT + " where branch_id = ? order by start_time, name", branchId);
	}

	public Optional<ShiftRow> findById(UUID branchId, UUID shiftId) {
		return db.one(db.service(), ShiftRow.class, SELECT + " where branch_id = ? and id = ?", branchId, shiftId);
	}

	public Optional<ShiftRow> insert(Map<String, Object> columns) {
		return db.insertReturning(db.service(), ShiftRow.class, "shifts", columns);
	}

	public void update(UUID branchId, UUID shiftId, Map<String, Object> columns) {
		db.updateColumns(db.service(), "shifts", columns, "branch_id = ? and id = ?", branchId, shiftId);
	}

	/** Xoá ca; giao dịch POS và mã QR đang gắn ca này được bỏ gắn (shift_id = null). */
	public void delete(UUID branchId, UUID shiftId) {
		db.update(db.service(), "update qr_codes set shift_id = null where shift_id = ? and branch_id = ?", shiftId,
				branchId);
		db.update(db.service(), """
				update pos_transactions set shift_id = null
				where shift_id = ? and integration_id in (select id from pos_integrations where branch_id = ?)
				""", shiftId, branchId);
		db.update(db.service(), "delete from shifts where branch_id = ? and id = ?", branchId, shiftId);
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record ShiftRow(UUID id, @JsonProperty("branch_id") UUID branchId, String name,
			@JsonProperty("start_time") String startTime, @JsonProperty("end_time") String endTime,
			@JsonProperty("on_duty_manager_id") UUID onDutyManagerId, @JsonProperty("created_at") Instant createdAt) {
	}

}
