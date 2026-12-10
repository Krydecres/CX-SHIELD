# Test Cases — SCRUM-541: [E36.3] Kiểm thử chức năng truy cập hỗ trợ và cờ tính năng

- **Story:** SCRUM-480 [E36.3] Truy cập Hỗ trợ có Kiểm soát & Cờ Tính năng theo Gói — màn D6-12
- **Task code:** SCRUM-496 (Hiếu Vũ Đức), đã merge vào `dev`. Trên Jira task code vẫn ở trạng thái Idea, chưa có comment kết quả
- **Loại kiểm thử:** Kiểm thử chức năng (qa-bb, hộp đen, thủ công)
- **Phiên bản kiểm thử:** `dev` @ `bbd8164`
- **Người thực hiện:** Phạm Hữu Đức
- **Ngày thực hiện:** 10/12/2026

## 1. Điều kiện chuẩn bị

1. Backend `dev` cổng 8080 với `backend/.env` nhóm; web Flutter cổng 3000 (`--dart-define-from-file=config/app.json`).
2. Tài khoản `pdu***@gmail.com` (Google, OWNER Krydecres Stores). Nhóm chưa có tài khoản PLATFORM_ADMIN thử nghiệm (duy nhất là tài khoản của Hiếu), nên quyền PLATFORM_ADMIN được cấp **chỉ trên backend máy kiểm thử** qua `CXSHIELD_PLATFORM_ADMIN_EMAILS=<email tài khoản kiểm thử>` (cấu hình `cxshield.platform.admin-emails` có sẵn trong code). Ca kiểm tra chặn người không có quyền chạy lại khi tắt cấu hình này.
3. Gọi API bằng `curl`, lưu nguyên request / response vào `evidence/*.txt` (thay Postman collection: lệnh chạy lại được y hệt).
4. Dữ liệu thử tạo trên Supabase nhóm (thuê bao thử, domain thử, ghi đè cờ, phiên hỗ trợ) đều đã xoá / trả lại sau kiểm thử; audit_logs được giữ làm bằng chứng.

## 2. Danh sách test case

| ID | Nhóm | Tên test case | Điều kiện đầu vào | Các bước | Kết quả mong đợi | Kết quả thực tế | Trạng thái | Bằng chứng | Bug ID |
| :-- | :-- | :-- | :-- | :-- | :-- | :-- | :-- | :-- | :-- |
| TC-01 | Chức năng | Danh sách cờ tính năng | PLATFORM_ADMIN | 1. Mở /#/platform/flags | Hiện cờ, mặc định bật/tắt | 4 cờ: google_review_inbox, mobile_app, platform_console (bật), saas_metrics (tắt) | **PASS** | evidence/TC-01_PASS.jpg | — |
| TC-02 | Chức năng | Khoá cờ sai định dạng (luồng sai) | TC-01 | 1. Thêm cờ `Bad Key` | Báo lỗi | "Khóa chỉ gồm a-z, 0-9, dấu gạch dưới và bắt đầu bằng…" | **PASS** | evidence/TC-02_PASS.jpg | — |
| TC-03 | Chức năng | Khoá cờ trùng (luồng sai) | TC-01 | 1. Thêm cờ `mobile_app` | Báo trùng | "Khóa cờ này đã tồn tại." | **PASS** | evidence/TC-03_PASS.jpg | — |
| TC-04 | Chức năng | Ghi đè theo cơ sở hiển thị trong danh sách | TC-01 | 1. Ghi đè google_review_inbox: Krydecres Stores = tắt, có lý do | Dòng ghi đè có tên cơ sở, trạng thái, lý do | "Krydecres Stores · tắt · QA SCRUM-541 TC-05 tat thu" | **PASS** | evidence/TC-05_PASS_b.jpg | — |
| TC-05 | Chức năng | Cờ hiệu lực của cơ sở đổi theo ghi đè | TC-04 | 1. Tải lại phiên OWNER<br>2. Xem `GET /feature-flags` | google_review_inbox=false | Đúng: `{"google_review_inbox":false,…}` | **PASS** | evidence/TC-05_PASS_a.jpg, evidence/TC-07_FAIL_c_network.txt | — |
| TC-06 | Chức năng | Cờ tắt: điện thoại ẩn tab Đánh giá | TC-05, 375×812 | 1. Xem thanh điều hướng dưới | Không còn tab Đánh giá | Trước: Hôm nay / Khiếu nại / Đánh giá / Thêm; sau: Hôm nay / Khiếu nại / Thêm | **PASS** | evidence/TC-06_PASS_a_mobile-truoc.jpg, evidence/TC-06_PASS_b_mobile-sau.jpg | — |
| TC-07 | Chức năng | Cờ tắt: desktop và API (luồng sai) | TC-05, 1440×900 | 1. Xem sidebar<br>2. Mở /#/reviews | Tính năng bị tắt | Menu "Đánh giá Google" vẫn hiện, trang mở được, `GET /reviews` 200 | **FAIL** | evidence/TC-07_FAIL_a…c | SCRUM-584 |
| TC-08 | Chức năng | Bỏ ghi đè → cờ về mặc định | TC-04 | 1. Bấm X trên dòng ghi đè<br>2. Xem `/feature-flags` | google_review_inbox=true | "Đã bỏ ghi đè của Krydecres Stores."; cờ trở lại true (không hỏi xác nhận) | **PASS** | evidence/TC-08_PASS.jpg, evidence/TC-08_TC-09_network.txt | — |
| TC-09 | Chức năng | Ghi đè theo gói | Krydecres Stores dùng gói Cơ bản (thuê bao thử) | 1. saas_metrics: gói Cơ bản = bật<br>2. Xem `/feature-flags` của OWNER | saas_metrics=true dù mặc định tắt | Đúng (không có dòng audit — ghi vào SCRUM-588) | **PASS** | evidence/TC-09_PASS_a.jpg, evidence/TC-08_TC-09_network.txt | — |
| TC-10 | Chức năng | Mở phiên hỗ trợ khi chưa chọn cơ sở (luồng sai) | Tab Truy cập hỗ trợ | 1. Không chọn cơ sở, lý do `abc` → Mở phiên | Báo lỗi | "Vui lòng chọn cơ sở." | **PASS** | evidence/TC-10_PASS.jpg | — |
| TC-11 | Chức năng | Lý do dưới 5 ký tự (giá trị biên, luồng sai) | TC-10 | 1. Chọn Krydecres Stores, lý do `abc` | Báo lỗi | "Vui lòng ghi lý do cụ thể (ít nhất 5 ký tự)." | **PASS** | evidence/TC-11_PASS.jpg | — |
| TC-12 | Chức năng | Mở phiên 30 phút, kết thúc sớm (chuyển trạng thái) | TC-11 | 1. 30 phút, lý do hợp lệ → Mở phiên<br>2. Kết thúc | Đang mở còn ~30 phút → Đã kết thúc; audit CREATE / REVOKE | Đang mở 11:55 → 12:25 "còn 29 phút"; Kết thúc → "Đã kết thúc"; `expires_at - granted_at` = 30 phút; audit đủ | **PASS** | evidence/TC-12_PASS_a…c, evidence/TC-12_supabase_audit.txt | — |
| TC-13 | Chức năng | Vào cơ sở dưới quyền hỗ trợ trong thời hạn phiên | TC-12 đang mở | 1. Tìm thao tác vào cơ sở | Vào xem được dữ liệu cơ sở, hết hạn thì mất quyền | Không có thao tác nào ngoài "Kết thúc" | **FAIL** | evidence/TC-13_FAIL_a…b | SCRUM-583 |
| TC-14 | Chức năng | Tài khoản không phải PLATFORM_ADMIN bị chặn (luồng sai) | Tắt allowlist | 1. Mở /#/platform/flags | 403, thông báo | "Chỉ nhân sự vận hành nền tảng mới được quản lý cờ tính năng." | **PASS** | evidence/TC-14_PASS.jpg | — |
