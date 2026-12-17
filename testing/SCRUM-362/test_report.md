# Test Report — SCRUM-362: [E4.2] Kiểm thử mã nguồn tùy biến thương hiệu trang khảo sát

- **Mã task Jira:** `SCRUM-362` (`qa-wb`, `Sau-MVP`)
- **Story cha:** `SCRUM-132` (`[E4.2] Tùy biến thương hiệu trang khảo sát`)
- **Task code kiểm thử:** `SCRUM-276` (`origin/dev@70bcfeb`)
- **Nhánh kiểm thử:** `test/SCRUM-362-e4-2-branding`
- **Người thực hiện:** Dong Gun Lê Ngô
- **Ngày lập báo cáo:** `09/12/2026`
- **Quy chuẩn áp dụng:** Test Plan CX-SHIELD v2.0 (07/12/2026)

---

## 1. Tổng hợp kết quả

| Chỉ số | Số lượng | Tỷ lệ |
| :--- | :---: | :---: |
| **Tổng số Test Case** | **8** | **100%** |
| **PASS** | **6** | **75.0%** |
| **FAIL** | **2** (`TC-03`, `TC-05`) | **25.0%** |
| **BLOCKED** | **0** | **0%** |
| **Bug phát hiện mới** | **2** (`SCRUM-573`, `SCRUM-574`) | — |

### Kết quả chạy lệnh thực tế
- Backend E4.2 (`BrandSettingsE42SourceTest` + `BrandSettingsServiceTest`): **10/10 PASS** (`BUILD SUCCESS`, 28.3s) — `evidence/TC-01_to_TC-06_backend_wb.txt`.
- Frontend E4.2 (`brand_settings_test.dart`): **4/4 PASS**, `flutter analyze`: **No issues found!** — `evidence/TC-07_TC-08_frontend_wb.txt`.

---

## 2. Danh sách Bug đã tạo trên Jira

| Mã Bug Jira | Priority | Trạng thái | Tóm tắt | TC |
| :--- | :---: | :---: | :--- | :---: |
| **`SCRUM-573`** | Highest | `To Do` | `[E4.2][BrandSettingsRepository] findByBusinessId() gọi SupabaseAdminClient không kiểm tra SmokeTestMode làm lỗi 502 CI Smoke Test và 401 khi thiếu service_role key` | `TC-05` |
| **`SCRUM-574`** | High | `To Do` | `[E4.2][BrandSettingsService] Sai tên vai trò ALLOWED_ROLES dùng MANAGER thay vì BRANCH_MANAGER khiến Quản lý chi nhánh bị 403 Forbidden` | `TC-03` |
