# Test Report — SCRUM-382: [E23.1] Kiểm thử tự động quản lý API key

## 1. Mục tiêu và phạm vi

Biến các luồng chính và luồng sai quan trọng của API key (SCRUM-282) thành script Playwright chạy lại được để dùng cho kiểm thử hồi quy: chặn truy cập khi chưa đăng nhập / thiếu key / key sai, vòng đời key (tạo, liệt kê, thu hồi, tạo lại), đọc dữ liệu qua API ngoài, request log.

## 2. Môi trường

| Thành phần | Cấu hình |
| :-- | :-- |
| Mã nguồn | `dev` @ `70bcfeb` |
| Backend | Java 21, cổng 8080, Supabase nhóm |
| Công cụ | Node 26, `@playwright/test` theo `package-lock.json`, `playwright.config.js` của dự án |

## 3. Tổng hợp

| Tổng | PASS | FAIL | BLOCKED | NOT RUN | Bug |
| :-: | :-: | :-: | :-: | :-: | :-: |
| 12 | 4 | 1 | 7 | 0 | 1 |

## 4. Kết quả

- Nhóm không cần tài khoản (TC-01..05): 4/5 đạt; TC-04 lỗi vì backend trả 502 thay vì 401 khi tra key (SCRUM-553).
- Nhóm vòng đời key (TC-06..12): script tự bỏ qua vì chưa có token OWNER thử nghiệm trong biến môi trường. Kể cả có token, các ca này sẽ lỗi do SCRUM-553 (đã xác nhận bằng gọi tay trong SCRUM-380 TC-09).

## 5. CI

Chưa đưa script vào `.github/workflows/smoke-test.yml`: CI chạy backend profile `smoke` (repository giả trong bộ nhớ) nhưng `ApiKeyRepository` không có bản giả, TC-04 sẽ luôn đỏ cho tới khi SCRUM-553 được sửa. Đưa vào CI sau khi sửa và chạy lại xanh 3 lần.

## 6. Danh sách bug

| Mã | Tiêu đề | Mức độ | Trạng thái |
| :-- | :-- | :-- | :-- |
| SCRUM-553 | Bảng api_keys, api_request_logs, customer_segments trên Supabase lệch schema với code | Highest | To Do |

## 7. Kết luận

**Chưa đạt.** Script đã sẵn sàng và ổn định (4 lần chạy cùng kết quả), nhưng còn 1 FAIL và 7 BLOCKED do SCRUM-553. Chạy lại toàn bộ với token OWNER thử nghiệm sau khi bug được sửa.
