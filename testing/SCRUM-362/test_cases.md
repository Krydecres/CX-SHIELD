# Test Cases — SCRUM-362: [E4.2] Kiểm thử mã nguồn tùy biến thương hiệu trang khảo sát

- **Mã task Jira:** `SCRUM-362` (`qa-wb`, `Sau-MVP`)
- **Story cha:** `SCRUM-132` (`[E4.2] Tùy biến thương hiệu trang khảo sát`)
- **Task code kiểm thử:** `SCRUM-276` (`origin/dev@70bcfeb`)
- **Nhánh kiểm thử:** `test/SCRUM-362-e4-2-branding`
- **Người thực hiện:** Dong Gun Lê Ngô
- **Ngày thực hiện:** `09/12/2026`
- **Test scripts:**
  - Backend: `backend/src/test/java/com/cxshield/backend/brand/BrandSettingsE42SourceTest.java`
  - Frontend (sẵn có): `frontend/test/brand_settings_test.dart`

---

## Bảng Test Cases Kiểm thử mã nguồn (8 TC: 6 PASS | 2 FAIL | 0 BLOCKED)

| ID | Nhóm | Tên test case | Điều kiện đầu vào | Các bước | Kết quả mong đợi | Kết quả thực tế | Trạng thái | Bằng chứng | Bug ID |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- | :---: | :--- | :--- |
| `TC-01` | Security (JWT) | Chặn `GET/PUT /api/v1/businesses/{id}/brand-settings` khi không có JWT | `MockMvc` không JWT | 1. Gọi `GET` và `PUT /brand-settings` không Authorization header. | Trả HTTP `401 Unauthorized`, không gọi xuống service. | PASS (`rejectsUnauthenticatedBrandSettingsRequests`). | `PASS` | `evidence/TC-01_to_TC-06_backend_wb.txt` | — |
| `TC-02` | Input Validation | Cho phép `GET/PUT` có JWT hợp lệ và chặn mã màu hex sai định dạng (`400`) | `MockMvc` với JWT test `OWNER` | 1. `GET` trả cấu hình thương hiệu.<br>2. `PUT` với `primaryColor="not-a-hex"`. | `GET` trả `200 OK`; `PUT` sai hex trả `400 Bad Request`. | PASS (`allowsAuthorizedRequestsAndRejectsInvalidHexColor`). | `PASS` | `evidence/TC-01_to_TC-06_backend_wb.txt` | — |
| `TC-03` | Authorization | Kiểm tra quyền cập nhật thương hiệu của vai trò Quản lý chi nhánh (`BRANCH_MANAGER`) | `BrandSettingsService` với `MembershipRow(role = "BRANCH_MANAGER")` | 1. Gọi `updateBrandSettings()` với vai trò `BRANCH_MANAGER`. | Cho phép `OWNER` và `BRANCH_MANAGER` cập nhật cấu hình thương hiệu. | FAIL: `BrandSettingsService.java:27` dùng `Set.of("OWNER", "MANAGER")` thay vì `BRANCH_MANAGER`, nên tài khoản `BRANCH_MANAGER` bị chặn `403 Forbidden`. | `FAIL` | `evidence/TC-01_to_TC-06_backend_wb.txt` | `SCRUM-574` |
| `TC-04` | Security (URL) | Chặn `logoUrl` ngoài hệ thống Supabase Storage (`INVALID_LOGO_URL`) | `BrandSettingsService` với `logoUrl = "https://evil.com/x.png"` | 1. Gọi `updateBrandSettings()` với URL bên ngoài. | Trả `400 Bad Request` kèm mã `INVALID_LOGO_URL`. | PASS (`rejectsExternalLogoUrl`). | `PASS` | `evidence/TC-01_to_TC-06_backend_wb.txt` | — |
| `TC-05` | Error Handling & Smoke Mode | Kiểm tra `BrandSettingsRepository.findByBusinessId()` hỗ trợ `SmokeTestMode` / fallback an toàn khi thiếu `SUPABASE_SERVICE_ROLE_KEY` | Rà soát `BrandSettingsRepository.java:32-40` | 1. Rà soát lời gọi `supabaseAdmin.select("brand_settings", ...)`. | Phải kiểm tra `SmokeTestMode` hoặc fallback khi thiếu `service_role` key để không làm lỗi API khảo sát công khai & CI Smoke Test. | FAIL: Không kiểm tra `SmokeTestMode` và không bắt lỗi fallback → gây HTTP 502/timeout 5 phút trên CI `Survey QR Smoke Test` và 401 trên local thiếu `service_role` key. | `FAIL` | `evidence/TC-01_to_TC-06_backend_wb.txt` | `SCRUM-573` |
| `TC-06` | Unit Test Coverage (BE) | Chạy unit test sẵn có của `SCRUM-276` (`BrandSettingsServiceTest`) | `BrandSettingsServiceTest.java` | 1. Chạy `BrandSettingsServiceTest` cùng `BrandSettingsE42SourceTest`. | Toàn bộ test PASS (`BUILD SUCCESS`). | PASS: **10/10 PASS** (`BrandSettingsServiceTest` 6/6 + `BrandSettingsE42SourceTest` 4/4). | `PASS` | `evidence/TC-01_to_TC-06_backend_wb.txt` | — |
| `TC-07` | Unit Test Coverage (FE) | Chạy unit/widget test sẵn có Frontend (`brand_settings_test.dart`) | `frontend/test/brand_settings_test.dart` | 1. Chạy `flutter test test/brand_settings_test.dart`. | Toàn bộ test PASS. | PASS: **4/4 PASS** (`All tests passed!`). | `PASS` | `evidence/TC-07_TC-08_frontend_wb.txt` | — |
| `TC-08` | Coding Conventions | Chạy `flutter analyze` trên thư mục `d3_06_brand_settings/` và `brand_settings_test.dart` | Nhánh `test/SCRUM-362-e4-2-branding` | 1. Chạy `flutter analyze`. | 0 lỗi và 0 cảnh báo. | PASS (`No issues found! (ran in 3.0s)`). | `PASS` | `evidence/TC-07_TC-08_frontend_wb.txt` | — |
