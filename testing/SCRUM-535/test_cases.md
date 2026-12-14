# Test Cases — SCRUM-535: [E36.1] Kiểm thử chức năng quản trị cơ sở thuê bao

- **Story:** SCRUM-478 [E36.1] Quản trị Cơ sở Thuê bao, Hạn mức & Trạng thái Dùng thử — màn D6-10
- **Task code:** SCRUM-494 (Hiếu Vũ Đức), đã merge vào `dev`. Trên Jira task code vẫn ở trạng thái Idea, chưa có comment kết quả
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
| TC-01 | Chức năng | Danh sách cơ sở hiển thị gói, hạn, hạn mức, trạng thái | PLATFORM_ADMIN | 1. Mở /#/platform/tenants | Bảng đủ cột, khớp CSDL | 6 cơ sở, đều "Chưa có gói" — khớp `subscriptions` có 0 dòng | **PASS** | evidence/TC-01_PASS.jpg | — |
| TC-02 | Chức năng | Tìm cơ sở theo tên (không phân biệt hoa thường) | TC-01 | 1. Gõ `maison` | Chỉ còn cơ sở chứa "Maison" | Còn Maison Coffee & Bistro, Maison Quận 1 | **PASS** | evidence/TC-02_PASS.jpg | — |
| TC-03 | Chức năng | Thuê bao còn 5 ngày hiện "Sắp hết hạn" (giá trị biên ≤ 7 ngày) | Thuê bao thử 15/11 → 15/12/2026 | 1. Làm mới danh sách | Trạng thái Sắp hết hạn, thẻ thống kê +1 | "15/12/2026 · còn 5 ngày", "Sắp hết hạn", thẻ "1 Sắp hết hạn", chi nhánh 1/1, QR 1/10 | **PASS** | evidence/TC-03_PASS.jpg, evidence/setup-subscription-thu.txt | — |
| TC-04 | Chức năng | Gia hạn 30 ngày ghi đúng hạn mới và nhật ký | TC-03 | 1. Gia hạn → 30 ngày, ghi chú → Gia hạn | Hạn 14/01/2027, trạng thái Đang hoạt động, audit_logs có before/after | Đúng như mong đợi; snackbar "Đã gia hạn Krydecres Stores thêm 30 ngày." | **PASS** | evidence/TC-04_PASS_a.jpg, evidence/TC-04_PASS_b_supabase.txt, evidence/TC-04_PASS_c.jpg | — |
| TC-05 | Chức năng | Gia hạn cơ sở chưa có gói (luồng sai) | Cơ sở NO_PLAN | 1. Gia hạn 30 ngày | Báo lỗi rõ | "Cơ sở này chưa có thuê bao để gia hạn." | **PASS** | evidence/TC-05_PASS.jpg | — |
| TC-06 | Chức năng | Số ngày gia hạn 0 (giá trị biên, luồng sai) | Hộp thoại gia hạn | 1. Nhập 0 → Gia hạn<br>2. Bấm nút "30 ngày" | Báo lỗi; chọn lại thì hết lỗi | Báo "Số ngày phải từ 1 đến 3650." đúng; nhưng chọn "30 ngày" lỗi đỏ vẫn còn | **FAIL** | evidence/TC-06_PASS_a.jpg, evidence/TC-06_FAIL_b.jpg | SCRUM-588 |
| TC-07 | Chức năng | Tạm khoá cơ sở có lý do | Krydecres Stores ACTIVE | 1. Tạm khoá, nhập lý do | Trạng thái Tạm khoá, nút Mở lại, audit REVOKE | Đúng như mong đợi | **PASS** | evidence/TC-07_PASS_a.jpg, evidence/TC-07_PASS_b.jpg | — |
| TC-08 | Chức năng | Cơ sở bị tạm khoá không dùng được hệ thống (luồng sai) | TC-07 | 1. Chủ cơ sở mở Tổng quan<br>2. Khách quét QR | Bị chặn | Tổng quan 200, khảo sát QR 200 — không bị chặn | **FAIL** | evidence/TC-08_FAIL_a.jpg, evidence/TC-08_FAIL_b_api.txt | SCRUM-580 |
| TC-09 | Chức năng | Mở lại cơ sở (chuyển trạng thái) | TC-07 | 1. Mở lại, nhập lý do | ACTIVE, audit UPDATE | Đúng như mong đợi, `businesses.status = ACTIVE` | **PASS** | evidence/TC-09_PASS_a.jpg, evidence/TC-09_PASS_b.jpg, evidence/TC-07_TC-09_supabase_audit.txt | — |
| TC-10 | Chức năng | Lọc theo trạng thái Tạm khoá | TC-07 | 1. Bộ lọc → Tạm khoá | Chỉ còn cơ sở bị khoá | Chỉ Krydecres Stores | **PASS** | evidence/TC-10_PASS.jpg | — |
| TC-11 | Chức năng | Tài khoản không phải PLATFORM_ADMIN bị chặn (luồng sai) | Tắt allowlist | 1. Mở /#/platform/tenants | 403, thông báo | "Chỉ nhân sự vận hành nền tảng mới được quản trị cơ sở thuê bao." | **PASS** | evidence/TC-11_PASS.jpg | — |
