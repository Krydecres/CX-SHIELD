# Test Report — SCRUM-351: [E7.2] Kiểm thử chức năng quản lý chi nhánh

## 1. Mục tiêu và phạm vi

Kiểm thử chức năng cho story SCRUM-141 [E7.2] Quản lý Danh mục Chi nhánh & Cơ sở Kinh doanh Tập trung (task code SCRUM-272, màn D3-03), mã nguồn `dev` @ `e4e0112`. Test case: `testing/SCRUM-351/test_cases.md`.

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
| 6 | 6 | 0 | 0 | 0 | 0 |

## 4. Danh sách bug

Không phát hiện bug.

## 5. Kết luận

**Đạt** điều kiện kết thúc (mục 10.2 Test Plan): mọi ca đã chạy, có bằng chứng, không có bug mở.
