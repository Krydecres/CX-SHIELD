# Test Report — SCRUM-374: [E9.2] Kiểm thử mã nguồn danh sách khách hàng phân nhóm

- **Mã task Jira:** `SCRUM-374` (`qa-wb`, `Sau-MVP`)
- **Story cha:** `SCRUM-147` (`[E9.2] Danh sách khách hàng phân nhóm`)
- **Task code kiểm thử:** `SCRUM-280` (`origin/dev@70bcfeb`)
- **Nhánh kiểm thử:** `test/SCRUM-374-e9-2-segments`
- **Người thực hiện:** Dong Gun Lê Ngô
- **Ngày lập báo cáo:** `09/12/2026`
- **Quy chuẩn áp dụng:** Test Plan CX-SHIELD v2.0 (07/12/2026)

---

## 1. Tổng hợp kết quả

| Chỉ số | Số lượng | Tỷ lệ |
| :--- | :---: | :---: |
| **Tổng số Test Case** | **8** | **100%** |
| **PASS** | **7** | **87.5%** |
| **FAIL** | **1** (`TC-03`) | **12.5%** |
| **BLOCKED** | **0** | **0%** |
| **Bug phát hiện mới** | **1** (`SCRUM-578`) | — |

### Kết quả chạy lệnh thực tế
- Backend E9.2 (`CustomerSegmentE92SourceTest` + `CustomerSegmentServiceTest`): **9/9 PASS** (`BUILD SUCCESS`, 14.3s) — `evidence/TC-01_to_TC-05_backend_wb.txt`.
- Frontend E9.2 (`customer_segments_page_test.dart`): **3/3 PASS**, `flutter analyze`: **No issues found!** — `evidence/TC-06_to_TC-08_frontend_wb.txt`.

---

## 2. Bug đã tạo trên Jira

| Mã Bug Jira | Priority | Trạng thái | Tóm tắt | TC |
| :--- | :---: | :---: | :--- | :---: |
| **`SCRUM-578`** | Low | `To Do` | `[E9.2][CustomerSegmentService] Tràn số nguyên safePage * safeSize khi page quá lớn gây IndexOutOfBoundsException (HTTP 500)` | `TC-03` |
