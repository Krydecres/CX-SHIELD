package com.cxshield.backend.repository;

import com.cxshield.backend.config.SmokeTestMode;
import com.cxshield.backend.entity.QrCode;
import com.cxshield.backend.db.Db;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Kho dữ liệu mã QR khảo sát.
 * Khi chạy profile smoke/CI hoặc khi khởi tạo không có Supabase (unit test), sử dụng dữ liệu mẫu trên RAM.
 * Trong môi trường Production (supabase != null && !smokeMode), tuyệt đối truy vấn Supabase thật.
 */
@Repository
public class QrCodeRepository {

    private final Db db;
    private final boolean smokeMode;
    private final Map<UUID, QrCode> store = new ConcurrentHashMap<>();
    private final Map<String, UUID> codeIndex = new ConcurrentHashMap<>();

    /**
     * Chế độ bộ nhớ trong, chỉ dùng cho unit test: nạp sẵn một mã QR mẫu.
     */
    public QrCodeRepository() {
        this(null, false);
    }

    public QrCodeRepository(Db db) {
        this(db, false);
    }

    @Autowired
    public QrCodeRepository(Db db, @Autowired(required = false) SmokeTestMode smokeTestMode) {
        this(db, smokeTestMode != null && smokeTestMode.isEnabled());
    }

    public QrCodeRepository(Db db, boolean smokeMode) {
        this.db = db;
        this.smokeMode = smokeMode;
        if (shouldUseStore()) {
            initSmokeData();
        }
    }

    private boolean shouldUseStore() {
        return db == null || smokeMode;
    }

    private void initSmokeData() {
        UUID qrId = UUID.fromString("c0eebc99-9c0b-4ef8-bb6d-6bb9bd380a33");
        UUID branchId = UUID.fromString("b0eebc99-9c0b-4ef8-bb6d-6bb9bd380a22");

        QrCode mcB04 = new QrCode(
                qrId,
                branchId,
                "MC-B04",
                "TABLE",
                "Bàn 04",
                "ACTIVE"
        );
        putInMemory(mcB04);
    }

    private void putInMemory(QrCode qrCode) {
        store.put(qrCode.getId(), qrCode);
        if (qrCode.getCode() != null) {
            codeIndex.put(qrCode.getCode().trim().toUpperCase(), qrCode.getId());
        }
    }

    public Optional<QrCode> findByCode(String code) {
        if (code == null || code.trim().isEmpty()) {
            return Optional.empty();
        }
        if (shouldUseStore()) {
            UUID id = codeIndex.get(code.trim().toUpperCase());
            if (id == null) return Optional.empty();
            QrCode qr = store.get(id);
            if (qr == null || !"ACTIVE".equalsIgnoreCase(qr.getStatus())) {
                return Optional.empty();
            }
            return Optional.of(qr);
        }
        return db.one(db.service(), QrCode.class,
                "select * from qr_codes where code = ? and status = 'ACTIVE' limit 1", code.trim());
    }

    public Optional<QrCode> findById(UUID id) {
        if (id == null) {
            return Optional.empty();
        }
        if (shouldUseStore()) {
            return Optional.ofNullable(store.get(id));
        }
        return db.one(db.service(), QrCode.class, "select * from qr_codes where id = ?", id);
    }

    public List<QrCode> findByBranchId(UUID branchId) {
        if (branchId == null) {
            return findAll();
        }
        if (shouldUseStore()) {
            return store.values().stream()
                    .filter(q -> branchId.equals(q.getBranchId()))
                    .toList();
        }
        return db.list(db.service(), QrCode.class, "select * from qr_codes where branch_id = ?", branchId);
    }

    public List<QrCode> findAll() {
        if (shouldUseStore()) {
            return List.copyOf(store.values());
        }
        return db.list(db.service(), QrCode.class, "select * from qr_codes");
    }

    public List<QrCode> findByBranchIdAndType(UUID branchId, String type) {
        return findByBranchId(branchId).stream()
                .filter(q -> type == null || type.isBlank() || type.equalsIgnoreCase(q.getType()))
                .toList();
    }

    public List<QrCode> findByMembershipId(UUID membershipId) {
        if (membershipId == null) return List.of();
        if (shouldUseStore()) {
            return store.values().stream()
                    .filter(q -> membershipId.equals(q.getMembershipId()))
                    .toList();
        }
        return db.list(db.service(), QrCode.class, "select * from qr_codes where membership_id = ?", membershipId);
    }

    public List<QrCode> findByShiftId(UUID shiftId) {
        if (shiftId == null) return List.of();
        if (shouldUseStore()) {
            return store.values().stream()
                    .filter(q -> shiftId.equals(q.getShiftId()))
                    .toList();
        }
        return db.list(db.service(), QrCode.class, "select * from qr_codes where shift_id = ?", shiftId);
    }

    public boolean existsByBranchAndCode(UUID branchId, String code, UUID excludeId) {
        if (branchId == null || code == null) return false;
        String normalizedCode = code.trim().toUpperCase();
        return findByBranchId(branchId).stream()
                .filter(q -> excludeId == null || !excludeId.equals(q.getId()))
                .anyMatch(q -> q.getCode() != null && normalizedCode.equals(q.getCode().trim().toUpperCase()));
    }

    public boolean existsActiveTarget(UUID branchId, String type, String normalizedName,
                                      UUID membershipId, UUID shiftId, UUID excludeId) {
        if (branchId == null || type == null) return false;
        return findByBranchId(branchId).stream()
                .filter(q -> "ACTIVE".equalsIgnoreCase(q.getStatus()))
                .filter(q -> excludeId == null || !excludeId.equals(q.getId()))
                .anyMatch(q -> {
                    if (!type.equalsIgnoreCase(q.getType())) return false;
                    return switch (type.toUpperCase()) {
                        case "STAFF" -> membershipId != null && membershipId.equals(q.getMembershipId());
                        case "SHIFT" -> shiftId != null && shiftId.equals(q.getShiftId());
                        default -> normalizedName != null && q.getName() != null
                                && normalizedName.equals(normalizeName(q.getName()));
                    };
                });
    }

    public static String normalizeName(String name) {
        return name == null ? "" : name.trim().replaceAll("\\s+", " ").toLowerCase();
    }

    public QrCode save(QrCode qrCode) {
        if (qrCode.getId() == null) {
            qrCode.setId(UUID.randomUUID());
        }
        if (shouldUseStore()) {
            putInMemory(qrCode);
            return qrCode;
        }
        db.upsert(db.service(), "qr_codes", "id", db.columns(qrCode));
        return qrCode;
    }
}
