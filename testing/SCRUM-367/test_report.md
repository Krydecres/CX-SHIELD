# Test Report — SCRUM-367: [E5.2] Kiểm thử tự động mã QR theo bàn, khu vực, nhân viên, ca

- **Mã task Jira:** `SCRUM-367` (`qa-auto`, `Sau-MVP`)
- **Story cha:** `SCRUM-135` (`[E5.2] Mã QR theo bàn, khu vực, nhân viên, ca`)
- **Task code kiểm thử:** `SCRUM-277` (`origin/dev@70bcfeb`)
- **Nhánh kiểm thử:** `test/SCRUM-367-e5-2-qr-management-auto`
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
| **Bug phát hiện mới** | **0** *(đã mở `SCRUM-577` từ `SCRUM-365` và lỗi biên dịch `SCRUM-546` trên `dev`)* | — |

### Kết quả chạy lệnh thực tế
- Backend Automation (`QrCodeE52AutomationTest`): **3/3 PASS** (`BUILD SUCCESS`) — `evidence/TC-01_to_TC-03_backend_auto.txt`.
- Backend Regression (`mvnw test`): **610/610 PASS** (`BUILD SUCCESS`, 37.3s) — `evidence/TC-05_backend_regression.txt`.
- Frontend Automation (`d3_10_qr_management_test.dart`): **1/1 PASS** — `evidence/TC-04_frontend_auto.txt`.
- Frontend Regression (`flutter test`): **355/355 PASS** (`All tests passed!`, 1m21s) — `evidence/TC-06_frontend_regression.txt`.
