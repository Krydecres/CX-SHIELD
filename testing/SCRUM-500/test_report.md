# Test Report — SCRUM-500: [E32.1] Kiểm thử tự động bật 2FA, đổi mật khẩu và khôi phục tài khoản

## 1. Mục tiêu và phạm vi

Kiểm thử tự động (qa-auto) cho story SCRUM-466 [E32.1] Xác thực Hai lớp (2FA), Đổi mật khẩu & Khôi phục Tài khoản (task code SCRUM-482, màn D6-01), mã nguồn `dev` @ `bbd8164`. Test case: `testing/SCRUM-500/test_cases.md`.

## 2. Môi trường

| Thành phần | Cấu hình |
| :-- | :-- |
| Mã nguồn | `dev` @ `bbd8164` (nhánh test `test/SCRUM-498-503-534-542-hieu`) |
| Backend | Java 21.0.12, Spring Boot, cổng 8080, `backend/.env` nhóm (Supabase thật); profile `smoke` cho script tự động |
| Frontend | Flutter 3.47.3 Web, cổng 3000 (backend chỉ cho CORS từ `http://localhost:3000`) |
| CSDL | Supabase nhóm `rpfuwnwanlbovozkykee`, migration `n6_e32_account_security.sql`, `n6_e36_3_flags_support_access.sql` đã chạy |
| Trình duyệt | Chromium (browser pane Claude desktop), Windows 11, khổ 1440×900 và 375×812 |
| Công cụ | JUnit 5 (`./mvnw test`), `flutter test`, `curl` (thay Postman), Playwright 1.64.1, Supabase SQL (đối chiếu dữ liệu) |

## 3. Tổng hợp

| Tổng | PASS | FAIL | BLOCKED | NOT RUN | Bug |
| :-: | :-: | :-: | :-: | :-: | :-: |
| 11 | 7 | 0 | 4 | 0 | 1 |

Chạy 3 lần liên tiếp trên backend profile smoke (cùng 4 script E32/E36 + smoke QR): mỗi lần **26 passed, 23 skipped**, kết quả giống nhau → ổn định. Script đã thêm vào bước test của `.github/workflows/smoke-test.yml` trong nhánh test này; link lượt chạy CI sẽ có khi mở pull request vào `dev`.

## 4. Danh sách bug

| Mã | Tiêu đề | Mức độ | Trạng thái |
| :-- | :-- | :-- | :-- |
| SCRUM-585 | API khôi phục mật khẩu lộ email đã đăng ký | Medium | To Do |

## 5. Kết luận

**Chưa đạt** điều kiện kết thúc (mục 10.2): 4 test case BLOCKED (thiếu tài khoản thử / dịch vụ ngoài). Task chuyển sang **Blocked**, chạy lại các ca FAIL / BLOCKED sau khi dev sửa bug và nhóm có tài khoản thử.
