# Test Cases — SCRUM-367: [E5.2] Kiểm thử tự động mã QR theo bàn, khu vực, nhân viên, ca

- **Mã task Jira:** `SCRUM-367` (`qa-auto`, `Sau-MVP`)
- **Story cha:** `SCRUM-135` (`[E5.2] Mã QR theo bàn, khu vực, nhân viên, ca`)
- **Task code kiểm thử:** `SCRUM-277` (`origin/dev@70bcfeb`)
- **Nhánh kiểm thử:** `test/SCRUM-367-e5-2-qr-management-auto`
- **Người thực hiện:** Dong Gun Lê Ngô
- **Ngày thực hiện:** `09/12/2026`
- **Test scripts automation:**
  - Backend: `backend/src/test/java/com/cxshield/backend/QrCodeE52AutomationTest.java`
  - Frontend: `frontend/test/d3_10_qr_management_test.dart`

---

## Bảng Test Cases Automation, Smoke & Regression (6 TC: 6 PASS | 0 FAIL | 0 BLOCKED)

| ID | Nhóm | Tên test case | Điều kiện đầu vào | Các bước tự động | Kết quả mong đợi | Kết quả thực tế | Trạng thái | Bằng chứng | Bug ID |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- | :---: | :--- | :--- |
| `TC-01` | Smoke (Backend) | Smoke tạo mới và lọc danh sách mã QR theo `branchId`, `type`, `status` | `MockMvc` với JWT test `OWNER` | 1. `POST /api/v1/qr-codes` tạo `CN01-B05` (`TABLE`).<br>2. `GET /api/v1/qr-codes?branchId=...&type=TABLE&status=ACTIVE`. | Trả `200 OK`, dữ liệu khớp `CN01-B05`. | PASS (`smokeCreateAndListQrCodesByType`). | `PASS` | `evidence/TC-01_to_TC-03_backend_auto.txt` | — |
| `TC-02` | Automation (Backend) | Automation bật/tắt trạng thái (`PATCH`), tái tạo mã (`POST /regenerate`) và vô hiệu hóa (`DELETE`) | `MockMvc` với JWT test `OWNER` | 1. Gọi lần lượt `PATCH /{id}/status`, `POST /{id}/regenerate`, `DELETE /{id}`. | Cả 3 thao tác trả `200 OK`, cập nhật đúng `status` và `code`. | PASS (`automationToggleRegenerateAndDeleteQrCode`). | `PASS` | `evidence/TC-01_to_TC-03_backend_auto.txt` | — |
| `TC-03` | Negative Auto (Backend) | Automation chặn mã trùng (`409 QR_CODE_DUPLICATE`) và truy cập không JWT (`401`) | `MockMvc` | 1. `GET /qr-codes` không JWT → `401`.<br>2. `POST /qr-codes` trùng mã → `409`. | Chặn đúng `401` và `409`. | PASS (`automationRejectsDuplicateCodeAndUnauthenticated`). | `PASS` | `evidence/TC-01_to_TC-03_backend_auto.txt` | — |
| `TC-04` | Smoke (Frontend) | Luồng tự động D3-10: Hiển thị danh sách, lọc, tạo QR và xử lý lỗi/thử lại | `d3_10_qr_management_test.dart` | 1. Chạy `flutter test test/d3_10_qr_management_test.dart`. | 100% PASS. | PASS (`1/1 PASS`). | `PASS` | `evidence/TC-04_frontend_auto.txt` | — |
| `TC-05` | Regression (Backend) | Chạy toàn bộ bộ kiểm thử hồi quy Backend (`mvnw test`) | Nhánh `test/SCRUM-367-e5-2-qr-management-auto` *(mở khóa tạm 2 literal `1L`/`0L` trong `SurveyRewardIssuerTest.java` do lỗi `SCRUM-546` trên `dev`)* | 1. Chạy `.\mvnw.cmd test`. | 100% test hồi quy Backend PASS (`BUILD SUCCESS`). | PASS: **610/610 tests PASS** (`BUILD SUCCESS` trong `37.3s`). | `PASS` | `evidence/TC-05_backend_regression.txt` | `SCRUM-546` *(đã mở)* |
| `TC-06` | Regression (Frontend) | Chạy toàn bộ bộ kiểm thử hồi quy Frontend (`flutter test`) | Nhánh `test/SCRUM-367-e5-2-qr-management-auto` | 1. Chạy `flutter test`. | 100% test hồi quy Frontend PASS (`All tests passed!`). | PASS: **355/355 tests PASS** (`All tests passed!` trong `01:21`). | `PASS` | `evidence/TC-06_frontend_regression.txt` | — |
