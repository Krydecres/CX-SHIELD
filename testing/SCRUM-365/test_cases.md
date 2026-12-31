# Test Cases — SCRUM-365: [E5.2] Kiểm thử mã nguồn mã QR theo bàn, khu vực, nhân viên, ca

- **Mã task Jira:** `SCRUM-365` (`qa-wb`, `Sau-MVP`)
- **Story cha:** `SCRUM-135` (`[E5.2] Mã QR theo bàn, khu vực, nhân viên, ca`)
- **Task code kiểm thử:** `SCRUM-277` (`origin/dev@70bcfeb`)
- **Nhánh kiểm thử:** `test/SCRUM-365-e5-2-qr-management`
- **Người thực hiện:** Dong Gun Lê Ngô
- **Ngày thực hiện:** `09/12/2026`
- **Test scripts:**
  - Backend: `backend/src/test/java/com/cxshield/backend/QrCodeE52SourceTest.java` (cùng `QrCodeControllerTest.java`, `QrCodeServiceTest.java`)
  - Frontend (sẵn có): `frontend/test/d3_10_qr_management_test.dart`

---

## Bảng Test Cases Kiểm thử mã nguồn (8 TC: 7 PASS | 1 FAIL | 0 BLOCKED)

| ID | Nhóm | Tên test case | Điều kiện đầu vào | Các bước | Kết quả mong đợi | Kết quả thực tế | Trạng thái | Bằng chứng | Bug ID |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- | :---: | :--- | :--- |
| `TC-01` | Security (JWT) | Chặn `GET/POST/DELETE /api/v1/qr-codes` khi không có JWT (`401`) | `MockMvc` không JWT | 1. Gọi `GET`, `POST`, `DELETE /api/v1/qr-codes` không Authorization header. | Trả HTTP `401 Unauthorized`, không gọi `QrCodeService`. | PASS (`rejectsUnauthenticatedQrManagementRequests`). | `PASS` | `evidence/TC-01_to_TC-06_backend_wb.txt` | — |
| `TC-02` | Security (Tenant Isolation) | Kiểm tra cô lập dữ liệu đa cơ sở khi gọi `GET /api/v1/qr-codes` không truyền `branchId` (`branchId = null`) | `QrCodeService` với JWT `OWNER` của Cơ sở A | 1. Gọi `getQrCodes(jwt, null, null, null, null)`.<br>2. Kiểm tra danh sách trả về. | Chỉ trả mã QR thuộc các chi nhánh của Cơ sở A hoặc bắt buộc truyền `branchId`. | FAIL: Trả về toàn bộ mã QR của mọi cơ sở khác (`A-B01` và cả `B-B99` của Tenant B) do `requireAnyManagerMembership()` không lọc theo `businessId`. | `FAIL` | `evidence/TC-01_to_TC-06_backend_wb.txt` | `SCRUM-577` |
| `TC-03` | Logic & Validation | Kiểm tra hỗ trợ đủ các loại đối tượng (`TABLE`, `AREA`, `STAFF`, `SHIFT`, `DEPARTMENT`, `COUNTER`) và chặn mã trùng (`409 QR_CODE_DUPLICATE`) | `QrCodeServiceTest` | 1. Chạy các test tạo mới/cập nhật/tái tạo mã QR. | Chặn mã trùng và đối tượng đang hoạt động trùng (`409`). | PASS (`QrCodeServiceTest` 6/6). | `PASS` | `evidence/TC-01_to_TC-06_backend_wb.txt` | — |
| `TC-04` | Logic (Status & Soft Delete) | Kiểm tra bật/tắt trạng thái (`PATCH/PUT /{id}/status`), tái tạo mã (`POST /{id}/regenerate`) và vô hiệu hóa (`DELETE /{id}`) | `QrCodeControllerTest` | 1. Chạy `QrCodeControllerTest`. | Cập nhật trạng thái và vô hiệu hóa đúng vào `qr_codes`. | PASS (`QrCodeControllerTest` 8/8). | `PASS` | `evidence/TC-01_to_TC-06_backend_wb.txt` | — |
| `TC-05` | Unit Test Coverage (BE) | Chạy toàn bộ bộ test Backend E5.2 (`QrCodeE52SourceTest` + `QrCodeControllerTest` + `QrCodeServiceTest`) | Nhánh `test/SCRUM-365-e5-2-qr-management` | 1. Chạy `.\mvnw.cmd test "-Dtest=QrCodeE52SourceTest,QrCodeControllerTest,QrCodeServiceTest"`. | 100% PASS (`BUILD SUCCESS`). | PASS: **16/16 PASS** (`BUILD SUCCESS`). | `PASS` | `evidence/TC-01_to_TC-06_backend_wb.txt` | — |
| `TC-06` | Security | Rà soát không hardcode secrets/token trong `QrCodeController.java`, `QrCodeService.java`, `d3_10_qr_management/` | `origin/dev@70bcfeb` | 1. Rà soát mã nguồn E5.2. | 0 secret hardcode. | PASS. | `PASS` | `evidence/TC-01_to_TC-06_backend_wb.txt` | — |
| `TC-07` | Unit Test Coverage (FE) | Chạy widget test sẵn có Frontend (`d3_10_qr_management_test.dart`) | `frontend/test/d3_10_qr_management_test.dart` | 1. Chạy `flutter test test/d3_10_qr_management_test.dart`. | Toàn bộ test PASS. | PASS: **1/1 PASS** (`All tests passed!`). | `PASS` | `evidence/TC-07_TC-08_frontend_wb.txt` | — |
| `TC-08` | Coding Conventions | Chạy `flutter analyze` trên `d3_10_qr_management/` và `d3_10_qr_management_test.dart` | Nhánh `test/SCRUM-365-e5-2-qr-management` | 1. Chạy `flutter analyze`. | 0 lỗi biên dịch (ghi nhận info deprecation nếu có). | PASS (0 error; ghi nhận 7 info `deprecated_member_use` / `unnecessary_underscores` trên `qr_management_page.dart`). | `PASS` | `evidence/TC-07_TC-08_frontend_wb.txt` | — |
