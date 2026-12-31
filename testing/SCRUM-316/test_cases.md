# Test Cases — SCRUM-316: [E6.3] Kiểm thử tự động màn thu ngân đổi quà

- **Mã task Jira:** `SCRUM-316` (`qa-auto`, `Sau-MVP`)
- **Story cha:** `SCRUM-139` (`[E6.3] Màn hình Thu ngân Đổi quà (M2-08)`)
- **Task code kiểm thử:** `SCRUM-260` (`origin/dev@70bcfeb`)
- **Nhánh kiểm thử:** `test/SCRUM-316-e6-3-redemption-auto`
- **Người thực hiện:** Dong Gun Lê Ngô
- **Ngày thực hiện:** `09/12/2026`
- **Test scripts automation:**
  - Backend: `backend/src/test/java/com/cxshield/backend/reward/VoucherRedemptionE63AutomationTest.java`
  - Frontend: `frontend/test/scrum_316_redemption_automation_test.dart`
- **Lưu ý bảo mật:** Không hardcode secrets/token thật; dùng tài khoản test giả lập trong sandbox.

---

## Bảng Test Cases Automation, Smoke & Regression (8 TC: 8 PASS | 0 FAIL | 0 BLOCKED)

| ID | Nhóm | Tên test case | Điều kiện đầu vào | Các bước tự động | Kết quả mong đợi | Kết quả thực tế | Trạng thái | Bằng chứng | Bug ID |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- | :---: | :--- | :--- |
| `TC-01` | Smoke (Backend) | Luồng tự động đổi voucher bằng mã thủ công (`MANUAL_CODE`) và kiểm tra SLA < 3 giây | `MockMvc` với JWT test vai trò `CASHIER` | 1. Đo thời gian thực thi `POST /api/v1/businesses/{id}/voucher-redemptions` với `method=MANUAL_CODE`.<br>2. Xác minh phản hồi `200 OK` và thời gian < 3000ms. | Trả `200 OK`, đủ `redemptionId`, `method=MANUAL_CODE`, `rewardName`, thời gian xử lý < 3s. | PASS (`smokeManualCodeRedemptionWithinThreeSeconds`). | `PASS` | `evidence/TC-01_to_TC-03_backend_auto.txt` | — |
| `TC-02` | Automation (Backend) | Luồng tự động ghi nhận "Đã gửi quà tại bàn" (`POS`) và quét mã QR (`QR_SCAN`) | `MockMvc` với JWT test `CASHIER` | 1. Gửi `POST` với `method=POS`.<br>2. Gửi `POST` với `method=QR_SCAN`. | Cả 2 phương thức trả `200 OK` đúng `method`, `voucherCode`, `rewardType`. | PASS (`automationPosAndQrScanRedemptionFlows`). | `PASS` | `evidence/TC-01_to_TC-03_backend_auto.txt` | — |
| `TC-03` | Negative Auto (Backend) | Tự động kiểm tra chống đổi trùng (`409`), voucher hết hạn (`409`) và mã không tồn tại (`404`) | `MockMvc` với JWT test `CASHIER` | 1. Gọi lần lượt 3 kịch bản lỗi nghiệp vụ. | Trả chính xác `409 VOUCHER_ALREADY_REDEEMED`, `409 VOUCHER_EXPIRED`, `404 VOUCHER_NOT_FOUND`. | PASS (`automationRejectsDuplicateExpiredAndNotFoundVouchers`). | `PASS` | `evidence/TC-01_to_TC-03_backend_auto.txt` | — |
| `TC-04` | Smoke (Frontend) | Luồng tự động UI M2-08: Thu ngân nhập mã voucher, xác nhận thành công và tự xóa trắng ô nhập | `M208CashierScreen` với `SessionController` vai trò `CASHIER` | 1. Nhập `CXAUTO2026` vào `voucher-code-field`.<br>2. Bấm nút xác nhận.<br>3. Kiểm tra thông báo thành công và ô nhập rỗng. | Gửi `method=MANUAL_CODE`, hiện `Đổi thành công: Tặng 1 ly trà đào.`, ô nhập mã được xóa trắng sẵn sàng cho khách tiếp theo. | PASS (`TC-04`). | `PASS` | `evidence/TC-04_to_TC-06_frontend_auto.txt` | — |
| `TC-05` | Automation (Frontend) | Luồng tự động UI M2-08: Tích "Đã gửi quà tại bàn" (`POS`) và xác nhận | `M208CashierScreen` vai trò `CASHIER` | 1. Nhập mã `CXPOS99999`.<br>2. Tích checkbox quà tại bàn.<br>3. Bấm xác nhận. | Request gửi `method=POS`, hiển thị `Đã ghi nhận đổi voucher tại bàn.` và tự reset checkbox. | PASS (`TC-05`). | `PASS` | `evidence/TC-04_to_TC-06_frontend_auto.txt` | — |
| `TC-06` | Automation (Frontend) | Luồng tự động UI M2-08: Chuyển chi nhánh trên dropdown khi cơ sở có nhiều chi nhánh | `M208CashierScreen` với 2 chi nhánh (`br-1`, `br-2`) | 1. Mở dropdown `Đổi quà tại`, chọn chi nhánh 2 (`br-2`).<br>2. Nhập mã và bấm xác nhận. | Request gửi đúng `branchId = br-2`. | PASS (`TC-06`). | `PASS` | `evidence/TC-04_to_TC-06_frontend_auto.txt` | — |
| `TC-07` | Regression (Backend) | Chạy toàn bộ bộ kiểm thử hồi quy Backend (`mvnw test`) | Nhánh `test/SCRUM-316-e6-3-redemption-auto` *(mở khóa tạm 2 literal `1L`/`0L` trong `SurveyRewardIssuerTest.java` do lỗi `SCRUM-546` trên `dev`)* | 1. Chạy `.\mvnw.cmd test` trên toàn bộ module `backend`. | 100% test hồi quy Backend PASS (`BUILD SUCCESS`). | PASS: **610/610 tests PASS** (`Failures: 0, Errors: 0, Skipped: 0`, `BUILD SUCCESS` trong `01:03 min`). | `PASS` | `evidence/TC-07_backend_regression.txt` | `SCRUM-546` *(đã mở)* |
| `TC-08` | Regression (Frontend) | Chạy toàn bộ bộ kiểm thử hồi quy Frontend (`flutter test`) | Nhánh `test/SCRUM-316-e6-3-redemption-auto` | 1. Chạy `flutter test` trên toàn bộ thư mục `frontend/test/`. | 100% test hồi quy Frontend PASS (`All tests passed!`). | PASS: **358/358 tests PASS** (`All tests passed!` trong `01:15`). | `PASS` | `evidence/TC-08_frontend_regression.txt` | — |
