# Test Report — SCRUM-376: [E9.2] Kiểm thử tự động danh sách khách hàng phân nhóm

- **Mã task Jira:** `SCRUM-376` (`qa-auto`, `Sau-MVP`)
- **Story cha:** `SCRUM-147` (`[E9.2] Danh sách khách hàng phân nhóm`)
- **Task code kiểm thử:** `SCRUM-280` (`origin/dev@70bcfeb`)
- **Nhánh kiểm thử:** `test/SCRUM-376-e9-2-segments-auto`
- **Người thực hiện:** Dong Gun Lê Ngô
- **Ngày lập báo cáo:** `09/12/2026`
- **Quy chuẩn áp dụng:** Test Plan CX-SHIELD v2.0 (07/12/2026)

---

## 1. Tổng hợp kết quả

| Chỉ số | Số lượng | Tỷ lệ |
| :--- | :---: | :---: |
| **Tổng số Test Case** | **6** | **100%** |
| **PASS** | **6** | **100%** |
| **FAIL** | **0** | **0%** |
| **BLOCKED** | **0** | **0%** |
| **Bug phát hiện mới** | **0** *(đã mở `SCRUM-578` từ `SCRUM-374` và lỗi biên dịch `SCRUM-546` trên `dev`)* | — |

### Kết quả chạy lệnh thực tế
- Backend Automation (`CustomerSegmentE92AutomationTest`): **3/3 PASS** (`BUILD SUCCESS`) — `evidence/TC-01_to_TC-03_backend_auto.txt`.
- Backend Regression (`mvnw test`): **610/610 PASS** (`BUILD SUCCESS`) — `evidence/TC-05_backend_regression.txt`.
- Frontend Automation (`customer_segments_page_test.dart`): **3/3 PASS** — `evidence/TC-04_frontend_auto.txt`.
- Frontend Regression (`flutter test`): **355/355 PASS** (`All tests passed!`, 1m15s) — `evidence/TC-06_frontend_regression.txt`.
