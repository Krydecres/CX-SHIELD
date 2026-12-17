# Test Cases — SCRUM-364: [E4.2] Kiểm thử tự động tùy biến thương hiệu trang khảo sát

- **Mã task Jira:** `SCRUM-364` (`qa-auto`, `Sau-MVP`)
- **Story cha:** `SCRUM-132` (`[E4.2] Tùy biến thương hiệu trang khảo sát`)
- **Task code kiểm thử:** `SCRUM-276` (`origin/dev@70bcfeb`)
- **Nhánh kiểm thử:** `test/SCRUM-364-e4-2-branding-auto`
- **Người thực hiện:** Dong Gun Lê Ngô
- **Ngày thực hiện:** `09/12/2026`
- **Test scripts automation:**
  - Backend: `backend/src/test/java/com/cxshield/backend/brand/BrandSettingsE42AutomationTest.java`
  - Frontend: `frontend/test/scrum_364_branding_automation_test.dart`

---

## Bảng Test Cases Automation, Smoke & Regression (6 TC: 6 PASS | 0 FAIL | 0 BLOCKED)

| ID | Nhóm | Tên test case | Điều kiện đầu vào | Các bước tự động | Kết quả mong đợi | Kết quả thực tế | Trạng thái | Bằng chứng | Bug ID |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- | :---: | :--- | :--- |
| `TC-01` | Smoke (Backend) | Smoke `PUT` + `GET /api/v1/businesses/{id}/brand-settings` cập nhật logo, màu chủ đạo và lời cảm ơn | `MockMvc` với JWT test `OWNER` | 1. `PUT` màu `#0f766e` + logo + lời cảm ơn.<br>2. `GET` đọc lại cấu hình. | Trả `200 OK`, màu chuẩn hóa `#0F766E`, logo & lời cảm ơn khớp. | PASS (`smokeUpdateAndFetchBrandSettings`). | `PASS` | `evidence/TC-01_TC-02_backend_auto.txt` | — |
| `TC-02` | Negative Auto (Backend) | Chặn `PUT /brand-settings` sai định dạng hex (`400`) và không có JWT (`401`) | `MockMvc` | 1. Gọi `PUT` không JWT → `401`.<br>2. Gọi `PUT` với `primaryColor="123456"` → `400`. | Chặn đúng mã lỗi `401` và `400`. | PASS (`rejectsInvalidColorAndUnauthenticatedAccess`). | `PASS` | `evidence/TC-01_TC-02_backend_auto.txt` | — |
| `TC-03` | Smoke (Frontend) | Luồng tự động D3-06: `OWNER` cập nhật màu chủ đạo `#0F766E`, lời cảm ơn và bấm Lưu | `BrandSettingsPage` với `_FakeBrandApi` | 1. Nhập màu & lời cảm ơn.<br>2. Bấm nút Lưu. | Gọi `updateBrandSettings()` thành công, lưu đúng dữ liệu mới. | PASS (`TC-03`). | `PASS` | `evidence/TC-03_TC-04_frontend_auto.txt` | — |
| `TC-04` | Negative Auto (Frontend) | Luồng tự động D3-06: Chặn lưu khi nhập mã màu hex không hợp lệ (`INVALID`) | `BrandSettingsPage` | 1. Nhập `INVALID` vào ô màu.<br>2. Bấm Lưu. | Không gọi API (`updateCalls == 0`). | PASS (`TC-04`). | `PASS` | `evidence/TC-03_TC-04_frontend_auto.txt` | — |
| `TC-05` | Regression (Backend) | Chạy toàn bộ bộ kiểm thử hồi quy Backend (`mvnw test`) | Nhánh `test/SCRUM-364-e4-2-branding-auto` *(mở khóa tạm 2 literal `1L`/`0L` trong `SurveyRewardIssuerTest.java` do lỗi `SCRUM-546` trên `dev`)* | 1. Chạy `.\mvnw.cmd test`. | 100% test hồi quy Backend PASS (`BUILD SUCCESS`). | PASS: **609/609 tests PASS** (`BUILD SUCCESS` trong `01:36 min`). | `PASS` | `evidence/TC-05_backend_regression.txt` | `SCRUM-546` *(đã mở)* |
| `TC-06` | Regression (Frontend) | Chạy toàn bộ bộ kiểm thử hồi quy Frontend (`flutter test`) | Nhánh `test/SCRUM-364-e4-2-branding-auto` | 1. Chạy `flutter test`. | 100% test hồi quy Frontend PASS (`All tests passed!`). | PASS: **357/357 tests PASS** (`All tests passed!` trong `01:09`). | `PASS` | `evidence/TC-06_frontend_regression.txt` | — |
