# Test Report — SCRUM-340: [E12.2] Kiểm thử tự động trả lời đánh giá Google theo mẫu

## 1. Mục tiêu và phạm vi

Kiểm thử tự động (qa-auto) cho story theo Test Plan 2.1 (mục 5).

## 2. Môi trường

- Mã nguồn: `dev` @ `fac0407` (kiểm thử lần đầu)
- Backend Spring Boot (JDBC, `backend/.env` mới của nhóm) cổng 8080, web Flutter cổng 3000 (`--dart-define-from-file=config/app.json`), Supabase nhóm, Chromium (browser pane) 1440×900, Windows 11. Tài khoản pdu\*\*\*@gmail.com — OWNER Krydecres Stores, chi nhánh Krydecres Stores.
- Backend `./mvnw test` 912/912 (ComplaintServiceTest 8, AlertRuleServiceTest 2, ReviewInboxServiceTest 13, ApiKeyServiceTest 11, Webhook* 32); Flutter `flutter test` 442/442.

## 3. Tổng hợp

| Tổng | PASS | FAIL | BLOCKED |
| :-- | :-- | :-- | :-- |
| 3 | 2 | 0 | 1 |

## 4. Danh sách bug

- Không có

## 5. Kết luận

Script nhóm A ổn định 3 lần và đã đưa vào CI; nhóm B BLOCKED do thiếu token tài khoản thử. **Chưa đạt** điều kiện kết thúc (mục 10.2). Ngoài bug trên, điều kiện bắt đầu (mục 10.1) chưa đủ: task code chưa chuyển In Review / chưa có comment kết quả, và CI trên dev đang đỏ (do script kiểm thử cũ, đã sửa trên nhánh test). Task chuyển Blocked.

## Kiểm thử lại trên dev ngày 15/12/2026 (chiều, sau khi Cường báo đã sửa)

- Môi trường: dev @ 8385c7e, backend thật + Supabase, web cổng 3000, tài khoản OWNER Krydecres Stores.
- Unit test: backend 904/904, Flutter 448/448 đạt.
- Commit mới của Cường từ 13/12 (`def69aa`, `bc7bde1`) sửa các bug E6 (SCRUM-549, 551, 564) và một phần màn khiếu nại; **không có thay đổi nào cho SCRUM-605, 606, 609**, bug trên Jira vẫn To Do, chưa có comment.
- SCRUM-609: ❌ vẫn lỗi – D4-06 nhập 0 → báo lỗi, sửa lại 3 thì thông báo lỗi cũ vẫn còn; xoá mẫu trả lời vẫn chưa có hộp xác nhận (code không đổi). Bằng chứng: `testing/SCRUM-330/evidence/retest-15-12/TC-609_FAIL_loi-cu-van-con.jpg`.
- Dữ liệu thử (leo thang 1 khiếu nại) đã xoá khỏi Supabase.
- Kết luận: chưa đạt điều kiện kết thúc (10.2). Giữ Blocked.
