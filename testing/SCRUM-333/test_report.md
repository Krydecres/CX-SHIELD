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

## Kiểm thử lại trên dev ngày 15/12/2026 (chiều, sau khi Cường báo đã sửa)

- Môi trường: dev @ 8385c7e, backend thật + Supabase, web cổng 3000, tài khoản OWNER Krydecres Stores.
- Unit test: backend 904/904, Flutter 448/448 đạt.
- Commit mới của Cường từ 13/12 (`def69aa`, `bc7bde1`) sửa các bug E6 (SCRUM-549, 551, 564) và một phần màn khiếu nại; **không có thay đổi nào cho SCRUM-605, 606, 609**, bug trên Jira vẫn To Do, chưa có comment.
- SCRUM-606: ❌ vẫn lỗi – không có bước "quản lý duyệt phương án"; ô voucher đền bù vẫn phải gõ UUID.
- SCRUM-607: ✅ đạt – ô Người phụ trách đã có "Phạm Hữu Đức" (OWNER). Bằng chứng: `testing/SCRUM-333/evidence/retest-15-12/TC-607_PASS_co-nguoi-phu-trach.jpg`.
- SCRUM-608: ⚠️ một phần – nút "Quay lại danh sách" đã chạy (cả khi mở bằng đường dẫn trực tiếp); **còn lỗi**: thời gian thô `2026-11-27 09:11:40.228007`, trạng thái STT `PENDING`, nhật ký `Escalated by <UUID>: priority NORMAL -> HIGH…` tiếng Anh, danh sách vẫn không hiện số sao và quá hạn SLA. Bằng chứng: `testing/SCRUM-318/evidence/retest-15-12/`, `testing/SCRUM-333/evidence/retest-15-12/TC-608_FAIL_*`.
- Dữ liệu thử (leo thang 1 khiếu nại) đã xoá khỏi Supabase.
- Kết luận: chưa đạt điều kiện kết thúc (10.2). Giữ Blocked.

## Kiểm thử lại trên dev ngày 15/12/2026 (tối, sau commit b4c8fa3 của Cường)

- Môi trường: dev @ b4c8fa3, backend thật + Supabase, web cổng 3000, tài khoản OWNER Krydecres Stores.
- Unit test: backend 913/913 (ComplaintServiceTest 14, ReviewInboxServiceTest 13), Flutter 457/457 (có `scrum_605_606_607_608_609_test.dart`).
- Trạng thái mới `pending_approval` lưu vào cột varchar không ràng buộc nên không cần migration.
- SCRUM-606: ⚠️ ĐẠT MỘT PHẦN – luồng duyệt chạy đúng: Đang xử lý → "Gửi quản lý duyệt" → "Chờ quản lý duyệt" (có nút Duyệt hoàn tất / Trả lại xử lý) → "Đã giải quyết"; nhật ký ghi đủ 3 bước bằng tiếng Việt. **Còn lỗi:** ô voucher đền bù vẫn là "ID voucher đền bù" phải gõ UUID. Ca nhân viên không được duyệt: BLOCKED (nhóm chưa có tài khoản nhân viên thử; unit test có kiểm tra). Bằng chứng: `testing/SCRUM-333/evidence/retest-15-12-toi/`.
- SCRUM-608: ⚠️ ĐẠT MỘT PHẦN – chi tiết: giờ `27/11/2026 09:11`, STT "Đang chờ chuyển giọng nói", nhật ký tiếng Việt (✅). **Còn lỗi:** danh sách D4-04 vẫn không hiện cảnh báo quá hạn SLA (API trả `overdue: true`) và số sao trong vòng tròn gần như không nhìn thấy. Bằng chứng: `testing/SCRUM-318/evidence/retest-15-12-toi/`.
- Dữ liệu thử (1 khiếu nại leo thang/duyệt, 1 mẫu trả lời) đã xoá khỏi Supabase.
- Kết luận: chưa đạt 10.2 (còn bug mở). Giữ Blocked.

## Kiểm thử lại trên dev ngày 15/12/2026 (khuya, sau commit 747746c của Cường)

- Môi trường: dev @ 747746c (chỉ đổi frontend), backend thật + Supabase, web cổng 3000, tài khoản OWNER Krydecres Stores.
- Unit test: Flutter 462/462; backend không đổi (913/913 ở lần trước).
- SCRUM-606: ✅ ĐẠT – ô "Voucher đền bù (nếu có)" là danh sách chọn gói voucher của cơ sở (khi chưa có gói thì báo "Doanh nghiệp chưa có gói voucher nào"). Tạo tạm gói "QA voucher den bu 15-12", chọn và lưu → nhật ký "voucher đền bù đã gắn". Bằng chứng: `testing/SCRUM-333/evidence/retest-15-12-khuya/`.
- SCRUM-608: ✅ ĐẠT – danh sách D4-04 hiện số sao chữ trắng trên nền đậm (3★, 2★) và huy hiệu đỏ "Quá hạn". Bằng chứng: `testing/SCRUM-318/evidence/retest-15-12-khuya/`.
- Dữ liệu thử (gói quà, khiếu nại đã gắn voucher) đã xoá khỏi Supabase.
- Kết luận: không còn bug mở → **đạt điều kiện kết thúc (10.2)**, chuyển Done.
