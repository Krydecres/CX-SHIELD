# Test Cases Hộp Trắng (`qa-wb`) — SCRUM-407 [E11.3] Bản tin tổng hợp AI định kỳ cho Chủ cơ sở (D5-04)

- **Subtask QA:** `SCRUM-407` (Story `SCRUM-154`, Task code `SCRUM-291`, Dev: Nguyễn Minh Đức, PR #117)
- **Màn hình / Phạm vi:** D5-04 (`/dashboard/ai-digest`)
- **Người thực hiện:** Đặng Ngọc Châu (`NgokChou`)
- **Ngày cập nhật:** 18/12/2026 (trên nhánh `dev` commit `54799fc`)
- **Chuẩn áp dụng:** `docs/Test-Plan-CX-SHIELD-v2.2.docx` (§5.2) & `docs/thong-nhat-thuat-ngu.md`

## Danh sách Test Cases (6 TCs)

| ID | Tên Test Case | Các bước thực hiện | Kết quả mong đợi | Kết quả thực tế | Trạng thái | Bằng chứng |
|---|---|---|---|---|---|---|
| TC-01 | Chạy unit test Backend & Frontend của E11.3 | Chạy `DigestServiceTest` và `ai_digest_screen_test.dart` | 100% unit test PASS | BE 10/10 PASS, FE 3/3 PASS | **PASS** | `TC-01_PASS_backend_unit_tests.txt, TC-01_PASS_frontend_unit_tests.txt` |
| TC-02 | Kiểm tra đọc/lưu cấu hình bản tin (`GET/PUT /ai/digest-settings`) & validate email người nhận thêm | Lưu cấu hình lịch tuần/tháng, kênh nhận, mục nội dung và gửi email sai định dạng | Hợp lệ trả 200 và lưu Supabase; email sai định dạng trả 400 | Đúng cả luồng lưu hợp lệ và validation 400 | **PASS** | `TC-02_03_04_PASS_supabase_api_probe.txt` |
| TC-03 | Kiểm tra xử lý an toàn khi gọi tạo bản tin lúc thiếu `ANTHROPIC_API_KEY` | Gọi `POST /ai/digests/generate` khi chưa có key Claude | Trả HTTP 503 `AI_NOT_CONFIGURED` rõ ràng, không trả 500 | Trả đúng HTTP 503 `AI_NOT_CONFIGURED` | **PASS** | `TC-02_03_04_PASS_supabase_api_probe.txt` |
| TC-04 | Kiểm tra RBAC nghiêm ngặt: CHỈ `OWNER` được truy cập | Gọi các endpoint `/ai/digests*` và `/ai/digest-settings` bằng `BM`, `CS`, `OUTSIDER` | Tất cả vai trò không phải `OWNER` đều bị chặn 403/404 | Chặn 403/404 chặt chẽ với BM, CS và Outsider | **PASS** | `TC-02_03_04_PASS_supabase_api_probe.txt` |
| TC-05 | Kiểm tra tĩnh Frontend (`flutter analyze`) cho D5-04 | Chạy `flutter analyze --no-pub` | 0 lỗi phân tích tĩnh | 0 issues | **PASS** | `TC-05_06_PASS_static_analyze.txt` |
| TC-06 | Kiểm tra Postman Collection & rà soát mã nguồn PR #117 | Tạo `SCRUM-407_E11_3.postman_collection.json` và review `DigestService` | Collection đầy đủ; không phát hiện lỗi bảo mật/logic | Đạt yêu cầu, sẵn sàng merge | **PASS** | `../postman/SCRUM-407_E11_3.postman_collection.json` |
