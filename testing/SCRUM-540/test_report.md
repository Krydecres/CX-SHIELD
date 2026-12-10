# Test Report — SCRUM-540: [E36.3] Kiểm thử mã nguồn truy cập hỗ trợ và cờ tính năng

## 1. Mục tiêu và phạm vi

Kiểm thử mã nguồn (qa-wb, hộp trắng) cho story SCRUM-480 [E36.3] Truy cập Hỗ trợ có Kiểm soát & Cờ Tính năng theo Gói (task code SCRUM-496, màn D6-12), mã nguồn `dev` @ `bbd8164`. Test case: `testing/SCRUM-540/test_cases.md`.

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
| 11 | 5 | 6 | 0 | 0 | 4 |

## 4. Danh sách bug

| Mã | Tiêu đề | Mức độ | Trạng thái |
| :-- | :-- | :-- | :-- |
| SCRUM-579 | Quyền PLATFORM_ADMIN lấy từ user_metadata.role do người dùng tự sửa được | Highest | To Do |
| SCRUM-583 | Phiên hỗ trợ chỉ ghi nhật ký, không cấp quyền vào cơ sở | Medium | To Do |
| SCRUM-584 | Tắt cờ chỉ ẩn tab trên điện thoại, desktop / API vẫn dùng được | Medium | To Do |
| SCRUM-588 | Thiếu unit test phân quyền / controller; thiếu audit ghi đè theo gói; lỗi nhỏ giao diện E36 | Low | To Do |

## 5. Kết luận

**Chưa đạt** điều kiện kết thúc (mục 10.2): còn bug mức High / Highest đang mở: SCRUM-579. Task chuyển sang **Blocked**, chạy lại các ca FAIL / BLOCKED sau khi dev sửa bug và nhóm có tài khoản thử.
