# Test Report — SCRUM-333: [E18.2] Kiểm thử chức năng quy trình xử lý sự cố và phân công

## 1. Mục tiêu và phạm vi

Kiểm thử chức năng (qa-bb, hộp đen, thủ công) cho story theo Test Plan 2.1 (mục 5).

## 2. Môi trường

- Mã nguồn: `dev` @ `fac0407` (kiểm thử lần đầu)
- Backend Spring Boot (JDBC, `backend/.env` mới của nhóm) cổng 8080, web Flutter cổng 3000 (`--dart-define-from-file=config/app.json`), Supabase nhóm, Chromium (browser pane) 1440×900, Windows 11. Tài khoản pdu\*\*\*@gmail.com — OWNER Krydecres Stores, chi nhánh Krydecres Stores.
- Backend `./mvnw test` 912/912 (ComplaintServiceTest 8, AlertRuleServiceTest 2, ReviewInboxServiceTest 13, ApiKeyServiceTest 11, Webhook* 32); Flutter `flutter test` 442/442.

## 3. Tổng hợp

| Tổng | PASS | FAIL | BLOCKED |
| :-- | :-- | :-- | :-- |
| 8 | 4 | 3 | 1 |

## 4. Danh sách bug

- SCRUM-606 (Medium) — Thiếu bước quản lý duyệt phương án xin lỗi/bồi thường; voucher phải gõ UUID
- SCRUM-607 (Medium) — Ô Người phụ trách không có ai (OWNER bị lọc bỏ)
- SCRUM-608 (Low) — Hiển thị khiếu nại: thiếu số sao/quá hạn, nhật ký tiếng Anh kèm UUID, thời gian thô, nút Quay lại không chạy khi mở bằng đường dẫn

## 5. Kết luận

**Chưa đạt** điều kiện kết thúc (mục 10.2). Ngoài bug trên, điều kiện bắt đầu (mục 10.1) chưa đủ: task code chưa chuyển In Review / chưa có comment kết quả, và CI trên dev đang đỏ (do script kiểm thử cũ, đã sửa trên nhánh test). Task chuyển Blocked.
