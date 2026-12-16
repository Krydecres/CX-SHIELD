# Test Report — SCRUM-355: [E7.3] Kiểm thử tự động phân quyền vai trò và nhân sự (RBAC)

## 1. Mục tiêu và phạm vi

Tự động hoá luồng chính của màn D3-04 (story SCRUM-142), chạy smoke test trong CI và hồi quy trên máy kiểm thử. Script: `e2e/scrum_273_e7_3_staff.spec.js`.

## 2. Môi trường

| Thành phần | Cấu hình |
| :-- | :-- |
| Mã nguồn | `dev` @ `e4e0112` (nhánh test `test/SCRUM-350-539-kiem-thu-duc-sprint2`) |
| Backend | Java 21, Spring Boot (JDBC), cổng 8080, `backend/.env` nhóm (Supabase thật); PLATFORM_ADMIN cấp tạm cho tài khoản thử qua `CXSHIELD_PLATFORM_ADMIN_EMAILS` (chỉ máy kiểm thử) |
| Frontend | Flutter Web, cổng 3000 |
| CSDL | Supabase nhóm `rpfuwnwanlbovozkykee` |
| Dữ liệu thử | Cơ sở thử "QA Kiem Thu 1612" (CN01, CN02), 3 tài khoản thử `qa.cx.*.1612@example.test` (Chủ cơ sở / Quản lý chi nhánh CN01 / Thu ngân CN02) đăng ký qua `POST /api/v1/public/auth/register` của backend local; SĐT thử 09000xxxxx. Không dùng tài khoản / cơ sở thật. Dữ liệu thử đã xoá sau kiểm thử |
| Công cụ | JUnit 5 (`./mvnw test`), `flutter test`, `curl` (thay Postman), Playwright, Supabase SQL (đối chiếu), trình duyệt Chromium 1440×900 |

## 3. Tổng hợp

| Tổng ca | Đạt | Lỗi đã biết (`test.fail`) | Bỏ qua khi không có token (CI) | Lỗi ngoài dự kiến |
| :-: | :-: | :-: | :-: | :-: |
| 9 | 9 | 0 | 6 | 0 |

- Có token: chạy 2 lần liên tiếp, cả hai lần **9/9 đạt** (gồm 0 ca lỗi đã biết được đánh dấu) → ổn định. Bằng chứng: `evidence/AUTO_playwright_co-token-lan1.txt`, `evidence/AUTO_playwright_co-token-lan2.txt`.
- Không token (giống CI): 3 đạt, 6 bỏ qua. Bằng chứng: `evidence/AUTO_playwright_khong-token.txt`.
- Đã thêm script vào bước Playwright của workflow `.github/workflows/smoke-test.yml`.

## 4. Bug liên quan

Không phát hiện bug qua kịch bản tự động.

## 5. Kết luận

**Đạt.** Kịch bản chạy ổn định, đã đưa vào CI.
