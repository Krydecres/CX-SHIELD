# Test Cases — SCRUM-506: [E32.3] Kiểm thử tự động phiên đăng nhập và thiết bị

- **Story cha:** SCRUM-468 (`[E32.3] Quản lý Phiên đăng nhập, Thiết bị & Lịch sử Truy cập`)
- **Task code liên quan:** SCRUM-484 (Dev: Hiếu Vũ Đức)
- **Loại kiểm thử:** Automation & Regression (`qa-auto`)
- **Nhánh test:** `test/SCRUM-506-e32-3-sessions-auto` (tạo từ `origin/dev@69b1d9a`)
- **Tester:** Dong Gun Lê Ngô
- **Ngày lập:** 10/12/2026

| Mã TC | Lớp kiểm thử | Kịch bản tự động | Kết quả mong đợi | Kết quả thực tế | Trạng thái |
|---|---|---|---|---|---|
| TC-AUTO-506-01 | Backend MockMvc (`AccountSecurityController`) | `POST /api/v1/security/sessions/current` với `User-Agent`, `X-Forwarded-For`, JWT `session_id` + `amr=oauth/totp` | HTTP `200`, trả `deviceName`, `ipAddress`, `loginMethod="GOOGLE_OAUTH_2FA"`, `current=true` | Khớp hoàn toàn | PASS |
| TC-AUTO-506-02 | Backend MockMvc (`AccountSecurityController`) | `GET /api/v1/security/sessions` khi có 2 phiên khác IP | HTTP `200`, trả `activeSessions` (2), `recentHistory` (2), và `anomalyWarning` chứa cả 2 IP | Khớp hoàn toàn | PASS |
| TC-AUTO-506-03 | Backend MockMvc (`AccountSecurityController`) | `DELETE /api/v1/security/sessions/{id}` (thu hồi thiết bị khác thành công 204; tự thu hồi thiết bị hiện tại trả 400 `CANNOT_REVOKE_CURRENT`) và `POST /api/v1/security/sessions/revoke-others` trả 204 | HTTP `204` cho thu hồi hợp lệ; HTTP `400` + `CANNOT_REVOKE_CURRENT` khi tự thu hồi | Khớp hoàn toàn | PASS |
| TC-AUTO-506-04 | Frontend Widget Test (`AccountSecurityPage` D6-03) | Render `AccountSecurityPage(initialTab: 2)` với 2 phiên hoạt động, cảnh báo bất thường đa IP và lịch sử 7 ngày | Hiển thị đúng `Đang đăng nhập (2)`, chip `Thiết bị này`, banner cảnh báo đa IP, danh sách lịch sử 7 ngày và nút `Thu hồi` chỉ hiển thị ở thiết bị khác | Khớp hoàn toàn | PASS |
| TC-AUTO-506-05 | Frontend Widget Test (`AccountSecurityPage` D6-03) | Bấm nút `Thu hồi` ở thiết bị lạ và bấm `Đăng xuất tất cả thiết bị khác` | Gọi đúng `DELETE /security/sessions/{id}` và `POST /security/sessions/revoke-others`, cập nhật lại danh sách và hiển thị thông báo thành công | Khớp hoàn toàn | PASS |
| TC-AUTO-506-06 | Full Regression Suite (Backend + Frontend) | Chạy toàn bộ bộ test hồi quy `mvnw test` (BE) và `flutter test` (FE) trên nhánh `test/SCRUM-506-e32-3-sessions-auto` | 100% test hồi quy BE và FE PASS, không phá vỡ chức năng hiện hữu | BE 749/749 PASS (`BUILD SUCCESS`), FE 401/401 PASS (`All tests passed!`) | PASS |
