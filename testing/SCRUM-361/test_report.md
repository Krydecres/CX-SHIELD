# Test Report — SCRUM-361: [E9.1] Kiểm thử tự động thu SĐT và gửi tin cảm ơn qua Zalo / SMS

## 1. Mục tiêu và phạm vi

Tự động hoá luồng chính của màn M2-01 (story SCRUM-146), chạy smoke test trong CI và hồi quy trên máy kiểm thử. Script: `e2e/scrum_275_e9_1_thank_you.spec.js`.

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
| 8 | 6 | 2 | 4 | 0 |

- Có token: chạy 2 lần liên tiếp, cả hai lần **8/8 đạt** (gồm 2 ca lỗi đã biết được đánh dấu) → ổn định. Bằng chứng: `evidence/AUTO_playwright_co-token-lan1.txt`, `evidence/AUTO_playwright_co-token-lan2.txt`.
- Không token (giống CI): 4 đạt, 4 bỏ qua. Bằng chứng: `evidence/AUTO_playwright_khong-token.txt`.
- Đã thêm script vào bước Playwright của workflow `.github/workflows/smoke-test.yml`.

## 4. Bug liên quan

| Mã | Tiêu đề | Mức độ | Người sửa |
| :-- | :-- | :-- | :-- |
| SCRUM-619 | [E9.1] Không gửi tin thật qua Zalo/SMS (bộ gửi luôn mô phỏng) | High | Châu |
| SCRUM-620 | [E9.1] Khách tự đặt delayMinutes; không có màn cài thời gian gửi | Medium | Châu |

## 5. Kết luận

Kịch bản đã hoàn thành và chạy ổn định, nhưng story còn bug mở nên task chưa đóng theo mục 10.2 Test Plan. Khi dev sửa: chạy lại, bỏ `test.fail` của ca tương ứng.
