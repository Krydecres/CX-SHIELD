# Test Report — SCRUM-381: [E23.1] Kiểm thử chức năng quản lý API key

## 1. Mục tiêu và phạm vi

Kiểm tra màn D5-13 Quản lý API Key chạy đúng user story SCRUM-176 từ góc nhìn chủ cơ sở: xem danh sách, tạo, thu hồi, tạo lại key, xem request logs, giao diện máy tính và điện thoại. Code: SCRUM-282, commit `891d5ad`, trên `dev` @ `70bcfeb`.

## 2. Môi trường

| Thành phần | Cấu hình |
| :-- | :-- |
| Backend | `dev` @ `70bcfeb`, Java 21, cổng 8080, Supabase nhóm |
| Web | Flutter Web, cổng 3000 |
| Trình duyệt | Chromium (browser pane Claude desktop), 1366×850 và giả lập 375×812 |
| Tài khoản | OWNER cơ sở Krydecres Stores |

## 3. Tổng hợp

| Tổng | PASS | FAIL | BLOCKED | NOT RUN | Bug |
| :-: | :-: | :-: | :-: | :-: | :-: |
| 10 | 1 | 4 | 5 | 0 | 3 |

## 4. Kết quả theo nhóm

| Nhóm | Kết quả |
| :-- | :-- |
| Xem danh sách / logs | FAIL — frontend gọi sai đường dẫn (SCRUM-554) |
| Tạo key | FAIL — sai đường dẫn (SCRUM-554); gọi đúng đường dẫn thì backend 502 vì schema Supabase (SCRUM-553) |
| Thu hồi / tạo lại / logs | BLOCKED do không tạo được key |
| Kiểm tra dữ liệu nhập | PASS — tên rỗng không gửi |
| Giao diện | FAIL — trang lồng 2 lớp khung admin trên cả máy tính và điện thoại (SCRUM-555) |
| Phân quyền | BLOCKED — chưa có tài khoản nhân viên thử nghiệm |

## 5. Danh sách bug

| Mã | Tiêu đề | Mức độ | Trạng thái |
| :-- | :-- | :-- | :-- |
| SCRUM-553 | Bảng api_keys, api_request_logs, customer_segments trên Supabase lệch schema với code | Highest | To Do |
| SCRUM-554 | Màn API Key gọi sai đường dẫn /api/v1/api/v1 | High | To Do |
| SCRUM-555 | Trang API Key bị lồng 2 lớp AdminShell | Medium | To Do |

## 6. Kết luận

**Chưa đạt.** Luồng chính (tạo key) không chạy được, theo mục 10.3 tạm dừng kiểm thử chức năng, chờ SCRUM-553 và SCRUM-554 được sửa rồi chạy lại toàn bộ 10 test case. Cần thêm tài khoản BRANCH_MANAGER / nhân viên thử nghiệm để chạy TC-10.
