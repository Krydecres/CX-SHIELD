# Test Report — SCRUM-358: [E24.1] Kiểm thử tự động nhật ký thao tác hệ thống

## 1. Mục tiêu và phạm vi

Tự động hoá luồng chính của màn D5-14 (story SCRUM-178), chạy smoke test trong CI và hồi quy trên máy kiểm thử. Script: `e2e/scrum_274_e24_1_audit_logs.spec.js`.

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
| 7 | 6 | 1 | 5 | 0 |

- Sau khi áp dụng migration (16/12): chạy lại 7/7 đạt, chỉ còn TC-05 (SCRUM-627) là lỗi đã biết — `evidence/AUTO_playwright_sau-migration.txt`.
- Trước migration: chạy 2 lần liên tiếp, cả hai lần **7/7 đạt** (lúc đó gồm 2 ca lỗi đã biết: TC-03 SCRUM-617, TC-05 SCRUM-627) → ổn định. Bằng chứng: `evidence/AUTO_playwright_co-token-lan1.txt`, `evidence/AUTO_playwright_co-token-lan2.txt`.
- Không token (giống CI): 2 đạt, 5 bỏ qua. Bằng chứng: `evidence/AUTO_playwright_khong-token.txt`.
- Đã thêm script vào bước Playwright của workflow `.github/workflows/smoke-test.yml`.

## 4. Bug liên quan

| Mã | Tiêu đề | Mức độ | Người sửa |
| :-- | :-- | :-- | :-- |
| SCRUM-617 | [E24.1] Nhật ký luôn trống: migration n5_e24_1_audit_logs chưa áp dụng lên CSDL nhóm (đã sửa: migration áp dụng 16/12, Done) | High | Châu |
| SCRUM-627 | [E24.1] Xuất Excel nhật ký luôn lỗi 400 INVALID_PAGE_SIZE | Medium | Châu |

## 5. Kết luận

Kịch bản đã hoàn thành và chạy ổn định, nhưng story còn bug mở nên task chưa đóng theo mục 10.2 Test Plan. Khi dev sửa: chạy lại, bỏ `test.fail` của ca tương ứng.
