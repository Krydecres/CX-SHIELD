# Test Report — SCRUM-369: [E21.1] Kiểm thử chức năng kênh đánh giá theo ngành

## 1. Mục tiêu và phạm vi

Kiểm thử chức năng cho story SCRUM-172 [E21.1] Tùy biến Kênh Điều hướng Đánh giá theo Ngành hàng (task code SCRUM-278, màn D3-08), mã nguồn `dev` @ `e4e0112`. Test case: `testing/SCRUM-369/test_cases.md`.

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
| 8 | 5 | 3 | 0 | 0 | 3 |

## 4. Danh sách bug

| Mã | Tiêu đề | Mức độ | Người sửa |
| :-- | :-- | :-- | :-- |
| SCRUM-621 | [E21.1] D3-08 luôn cấu hình chi nhánh đầu tiên | Medium | Châu |
| SCRUM-622 | [E21.1] M1-02 luôn ghi "Google Maps" dù điều hướng sang kênh khác | Medium | Châu |
| SCRUM-623 | [E21.1] Lỗi kiểm tra dữ liệu thành 500; URL "https://" hợp lệ; đổi tên kênh GOOGLE; thiếu test | Medium | Châu |

## 5. Kết luận

**Chưa đạt** điều kiện kết thúc (mục 10.2): còn bug Medium / Low đang mở; task chờ dev sửa hoặc nhóm đồng ý dời sang sprint sau. Chạy lại các ca FAIL / BLOCKED sau khi dev sửa.
