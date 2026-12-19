# Test Report — SCRUM-398: [E26.2] Kiểm thử mã nguồn cảnh báo khẩn gọi lại / SMS Flash (X4-03)

- **Mã task Jira:** `SCRUM-398` (`qa-wb`, `Sau-MVP`)
- **Story cha:** `SCRUM-184` (`[E26.2] Cảnh báo khẩn gọi lại / SMS Flash`)
- **Task code kiểm thử:** `SCRUM-288` (đã In Review)
- **Người thực hiện:** Cường 032 “Long Quốc Cường”
- **Ngày lập báo cáo:** `17/12/2026`
- **Nhánh kiểm thử:** `origin/dev`

---

## 1. Mục tiêu và phạm vi kiểm thử

Kiểm thử mã nguồn hộp trắng (`qa-wb`) cho chức năng cảnh báo khẩn (**X4-03 / E26.2**) trên nhánh `origin/dev`, bao gồm:

- Backend: `UrgentAlertController`, `UrgentAlertService`, `UrgentAlertRepository`, `UrgentMessenger`, `BranchAccessGuard`
- Database: bảng `notifications` (type `URGENT_SMS_FLASH`, `URGENT_CALL`, `URGENT_ACK`), bảng `urgent_alert_settings`
- Bảo mật: phân quyền `requireMember`/`requireManager`, validation số điện thoại, mask dữ liệu nhạy cảm

---

## 2. Môi trường kiểm thử

| Thành phần | Cấu hình |
|:---|:---|
| **Hệ điều hành** | Windows 11 (PowerShell 5.1) |
| **Backend** | Java 21, Spring Boot 4.0.0, Maven Wrapper |
| **Công cụ** | JUnit 5, Mockito, Spring MockMvc + JWT |
| **CSDL** | Supabase Postgres (bảng `notifications`, `urgent_alert_settings`) |

---

## 3. Bảng tổng hợp kết quả

| Chỉ số | Số lượng | Tỷ lệ |
|:---|:---:|:---:|
| **Tổng số Test Case** | **8** | **100%** |
| **PASS** | **8** | **100%** |
| **FAIL** | **0** | **0%** |
| **BLOCKED** | **0** | **0%** |
| **NOT RUN** | **0** | **0%** |
| **Tổng số Bug phát hiện** | **0** | — |

---

## 4. Kết quả theo nhóm kiểm thử

1. **TC-01 (Controller & phân quyền) — PASS:** `UrgentAlertController` đúng phân quyền: `list`/`acknowledge` dùng `requireMember`, `settings`/`test` dùng `requireManager`; `acknowledge` trả 204 NO_CONTENT; không có endpoint xóa/tắt.
2. **TC-02 (Service & business logic) — PASS:** `trigger()` chỉ gửi khi enabled/settings/phones khớp, catch `RuntimeException` không ném ra ngoài; `normalizePhones()` chuẩn hóa +84/84→0, pattern `0\d{9}`, max 5 số; `acknowledge()` kiểm tra `feedbackInBranch`, ghi `URGENT_ACK`; `mask()` che SĐT.
3. **TC-03 (Repository & truy vấn notifications) — PASS:** `findAlerts()` lọc theo `branch_id` và `submitted_at`; `insertNotification()` dùng `db.service()` (service_role); `feedbackInBranch()` ngăn truy cập chi nhánh khác.
4. **TC-04 (Validation đầu vào) — PASS:** `saveSettings()` chặn `phones` rỗng (`URGENT_PHONE_REQUIRED`), không chọn kênh (`URGENT_CHANNEL_REQUIRED`); `normalizePhones()` chặn SĐT sai (`URGENT_PHONE_INVALID`), >5 số (`URGENT_PHONE_LIMIT`).
5. **TC-05 (Xử lý lỗi gửi) — PASS:** `SendException` → `status='FAILED'`, `error_message` lưu; `insertNotification()` lỗi → log, không crash; `type` = `URGENT_SMS_FLASH`/`URGENT_CALL`.
6. **TC-06 (Bảo mật không lộ secret) — PASS:** Không phát hiện hardcode `SERVICE_ROLE`, `sk_`, `secret`, `password`, `Bearer`, `eyJ` trong package `urgent/`.
7. **TC-07 (Chạy unit test backend) — PASS:** `UrgentAlertServiceTest` **8/8 PASS**, `BUILD SUCCESS` (2026-12-18 01:53:54).
8. **TC-08 (Coding Conventions) — PASS:** Tên file và package đúng chuẩn; Javadoc có trên class chính.

---

## 5. Danh sách Bug phát hiện

| Mã theo dõi | Summary chuẩn Jira | Mức độ | Trạng thái | TC liên kết |
|:---|:---|:---:|:---:|:---:|
| — | — | — | — | — |

> Không phát hiện bug nào. Tất cả 8 test case PASS.

---

## 6. Liên kết scripts & bằng chứng

- **Test cases:** [test_cases.md](test_cases.md)
- **Test scripts:** [test_scripts.md](test_scripts.md)
- **Thư mục bằng chứng:** [evidence/](evidence/) (không cần chụp ảnh, kiểm thử mã nguồn)
- **Unit test report:** `backend/target/surefire-reports/com.cxshield.backend.urgent.UrgentAlertServiceTest.txt`

---

## 7. Comment mẫu dán lên Jira (SCRUM-398)

```
Kiểm thử mã nguồn SCRUM-398 (qa-wb, E26.2 X4-03) hoàn thành trên nhánh origin/dev.

Tổng số Test Case: 8
PASS: 8 | FAIL: 0 | NOT RUN: 0
Số Bug phát hiện: 0

Chi tiết:
- TC-01 Controller & phân quyền: PASS
- TC-02 Service & business logic: PASS
- TC-03 Repository & truy vấn notifications: PASS
- TC-04 Validation đầu vào: PASS
- TC-05 Xử lý lỗi gửi: PASS
- TC-06 Bảo mật không lộ secret: PASS
- TC-07 Chạy unit test UrgentAlertServiceTest: 8/8 PASS (BUILD SUCCESS)
- TC-08 Coding Conventions: PASS

Link artifacts: testing/SCRUM-398/
```
