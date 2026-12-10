# Test Report — SCRUM-503: [E32.2] Kiểm thử tự động đăng nhập Google giới hạn domain

## 1. Mục tiêu và phạm vi

Kiểm thử tự động (qa-auto) cho story SCRUM-467 [E32.2] Đăng nhập Doanh nghiệp bằng Google OAuth giới hạn Domain (task code SCRUM-483, màn D6-02), mã nguồn `dev` @ `bbd8164`. Test case: `testing/SCRUM-503/test_cases.md`.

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
| 12 | 5 | 1 | 6 | 0 | 1 |

Chạy 3 lần liên tiếp trên backend profile smoke (cùng 4 script E32/E36 + smoke QR): mỗi lần **26 passed, 23 skipped**, kết quả giống nhau → ổn định. Script đã thêm vào bước test của `.github/workflows/smoke-test.yml` trong nhánh test này; link lượt chạy CI sẽ có khi mở pull request vào `dev`.

## 4. Danh sách bug

| Mã | Tiêu đề | Mức độ | Trạng thái |
| :-- | :-- | :-- | :-- |
| SCRUM-559 | Sai phương thức / thiếu tham số trả 500 thay vì 4xx (bug cũ của E23, cùng gốc) | Low | To Do (bug cũ, đã comment thêm) |

## 5. Kết luận

**Chưa đạt** điều kiện kết thúc (mục 10.2): còn bug đang mở: SCRUM-559; 6 test case BLOCKED (thiếu tài khoản thử / dịch vụ ngoài). Task chuyển sang **Blocked**, chạy lại các ca FAIL / BLOCKED sau khi dev sửa bug và nhóm có tài khoản thử.
