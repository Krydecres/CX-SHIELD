# Test Report — SCRUM-365: [E5.2] Kiểm thử mã nguồn mã QR theo bàn, khu vực, nhân viên, ca

- **Mã task Jira:** `SCRUM-365` (`qa-wb`, `Sau-MVP`)
- **Story cha:** `SCRUM-135` (`[E5.2] Mã QR theo bàn, khu vực, nhân viên, ca`)
- **Task code kiểm thử:** `SCRUM-277` (`origin/dev@70bcfeb`)
- **Nhánh kiểm thử:** `test/SCRUM-365-e5-2-qr-management`
- **Người thực hiện:** Dong Gun Lê Ngô
- **Ngày lập báo cáo:** `09/12/2026`
- **Quy chuẩn áp dụng:** Test Plan CX-SHIELD v2.0 (07/12/2026)

---

## 1. Tổng hợp kết quả

| Chỉ số | Số lượng | Tỷ lệ |
| :--- | :---: | :---: |
| **Tổng số Test Case** | **8** | **100%** |
| **PASS** | **7** | **87.5%** |
| **FAIL** | **1** (`TC-02`) | **12.5%** |
| **BLOCKED** | **0** | **0%** |
| **Bug phát hiện mới** | **1** (`SCRUM-577`) | — |

### Kết quả chạy lệnh thực tế
- Backend E5.2 (`QrCodeE52SourceTest` + `QrCodeControllerTest` + `QrCodeServiceTest`): **16/16 PASS** (`BUILD SUCCESS`) — `evidence/TC-01_to_TC-06_backend_wb.txt`.
- Frontend E5.2 (`d3_10_qr_management_test.dart`): **1/1 PASS**; `flutter analyze`: 0 lỗi (7 cảnh báo `info` deprecated `value` trên `DropdownButtonFormField` tại `qr_management_page.dart`) — `evidence/TC-07_TC-08_frontend_wb.txt`.

---

## 2. Bug đã tạo trên Jira

| Mã Bug Jira | Priority | Trạng thái | Tóm tắt | TC |
| :--- | :---: | :---: | :--- | :---: |
| **`SCRUM-577`** | High | `To Do` | `[E5.2][QrCodeService] Gọi GET /api/v1/qr-codes không truyền branchId làm rò rỉ toàn bộ mã QR của các cơ sở khác (Cross-tenant Leak)` | `TC-02` |
