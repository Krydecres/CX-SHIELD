# Test Cases — SCRUM-502: [E32.2] Kiểm thử chức năng đăng nhập Google giới hạn domain

- **Story:** SCRUM-467 [E32.2] Đăng nhập Doanh nghiệp bằng Google OAuth giới hạn Domain — màn D6-02
- **Task code:** SCRUM-483 (Hiếu Vũ Đức), đã merge vào `dev`. Trên Jira task code vẫn ở trạng thái Idea, chưa có comment kết quả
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
| TC-01 | Chức năng | Mở tab Đăng nhập doanh nghiệp (D6-02) | OWNER | 1. /#/settings/security → D6-02 | Ô nhập domain, nút Thêm, công tắc bắt buộc tắt | Đúng như mong đợi, "Chưa cấu hình domain doanh nghiệp nào." | **PASS** | evidence/TC-01_PASS.jpg | — |
| TC-02 | Chức năng | Bật bắt buộc khi chưa có domain (luồng sai) | TC-01 | 1. Bật công tắc | Từ chối | "Cần thêm ít nhất một domain công ty trước khi bật chế độ này." | **PASS** | evidence/TC-02_PASS.jpg | — |
| TC-03 | Chức năng | Thêm domain sai định dạng (luồng sai) | TC-01 | 1. Nhập `abc` → Thêm domain | Từ chối | "Domain không đúng định dạng (ví dụ: nhakhoa.vn)." | **PASS** | evidence/TC-03_PASS.jpg | — |
| TC-04 | Chức năng | Thêm domain hợp lệ có https:// và chữ hoa | TC-01 | 1. Nhập `https://QA-Scrum502.example.com/` → Thêm | Chuẩn hoá thành chữ thường, trạng thái Chờ xác minh, hiện bản ghi TXT | `qa-scrum502.example.com`, "Chờ xác minh", `cx-shield-verify=…` | **PASS** | evidence/TC-04_PASS.jpg | — |
| TC-05 | Chức năng | Thêm trùng domain với tiền tố @ (luồng sai) | TC-04 | 1. Nhập `@qa-scrum502.example.com` | Từ chối trùng | "Domain qa-scrum502.example.com đã có trong danh sách." | **PASS** | evidence/TC-05_PASS.jpg | — |
| TC-06 | Chức năng | Xác minh DNS khi chưa có bản ghi TXT (luồng sai) | TC-04 | 1. Bấm "Xác minh DNS" | Báo chưa tìm thấy bản ghi | "Chưa tìm thấy bản ghi DNS TXT chứa … cho domain …" | **PASS** | evidence/TC-06_PASS.jpg | — |
| TC-07 | Chức năng | Bật bắt buộc khi domain chưa xác minh (chuyển trạng thái) | TC-04 | 1. Bật công tắc | Từ chối | "Cần xác minh ít nhất một domain (DNS TXT) trước khi bắt buộc đăng nhập Google." | **PASS** | evidence/TC-07_PASS.jpg | — |
| TC-08 | Chức năng | Màn đăng nhập nhận biết domain đã xác minh | Domain VERIFIED (đặt bằng SQL) | 1. `GET /public/auth/domain-policy?email=nv@qa-scrum502.example.com` | hasPolicy=true | `{"hasPolicy":true,"googleRequired":false,"allowedDomain":"qa-scrum502.example.com"}` | **PASS** | evidence/TC-08_PASS_api.txt | — |
| TC-09 | Chức năng | OWNER bật bắt buộc Google khi email của mình ngoài domain | TC-08, OWNER @gmail.com | 1. Bật công tắc<br>2. Tắt lại<br>3. Mở Tổng quan | Không cho bật, hoặc vẫn tắt lại được | Bật được; tắt lại 403; mọi API 403 → OWNER tự khoá. Gỡ bằng SQL | **FAIL** | evidence/TC-09_FAIL_a…e | SCRUM-581 |
| TC-10 | Chức năng | Xoá domain | Domain thử thứ hai | 1. Thêm `qa-xoa-scrum502.example.com`<br>2. Bấm Xoá | Biến khỏi danh sách | "Đã xoá domain khỏi danh sách." (không hỏi xác nhận) | **PASS** | evidence/TC-10_PASS_a.jpg, evidence/TC-10_PASS_b.jpg | — |
| TC-11 | Chức năng | Đăng nhập Google bằng tài khoản ngoài / trong domain công ty khi đã bắt buộc | Domain Google Workspace thật, bản ghi DNS | 1. Đăng nhập bằng tài khoản ngoài domain<br>2. Bằng tài khoản trong domain | Ngoài domain bị chặn, trong domain vào được | Nhóm chưa có domain Google Workspace / quyền DNS; không thao tác trên trang đăng nhập Google thật | **BLOCKED** | — | — |
