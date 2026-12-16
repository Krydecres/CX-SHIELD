# Test Report — SCRUM-360: [E9.1] Kiểm thử chức năng thu SĐT và gửi tin cảm ơn qua Zalo / SMS

## 1. Mục tiêu và phạm vi

Kiểm thử chức năng cho story SCRUM-146 [E9.1] Thu thập SĐT & Tự động Gửi Tin Cảm ơn kèm Voucher qua Zalo ZNS / SMS (task code SCRUM-275, màn M2-01), mã nguồn `dev` @ `e4e0112`. Test case: `testing/SCRUM-360/test_cases.md`.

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

| Tổng | PASS | FAIL | BLOCKED | NOT RUN | Bug |
| :-: | :-: | :-: | :-: | :-: | :-: |
| 6 | 4 | 2 | 0 | 0 | 2 |

## 4. Danh sách bug

| Mã | Tiêu đề | Mức độ | Người sửa |
| :-- | :-- | :-- | :-- |
| SCRUM-619 | [E9.1] Không gửi tin thật qua Zalo/SMS (bộ gửi luôn mô phỏng) | High | Châu |
| SCRUM-620 | [E9.1] Khách tự đặt delayMinutes; không có màn cài thời gian gửi | Medium | Châu |

## 5. Kết luận

**Chưa đạt** điều kiện kết thúc (mục 10.2): còn bug mức High đang mở (SCRUM-619). Chạy lại các ca FAIL / BLOCKED sau khi dev sửa.
