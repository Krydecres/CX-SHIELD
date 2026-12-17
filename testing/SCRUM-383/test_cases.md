# Test Cases — SCRUM-383: [E23.2] Kiểm thử mã nguồn webhook gửi sự kiện ra ngoài

- **Story:** SCRUM-177 [E23.2] Cấu hình Outbound Webhook Đa sự kiện — màn D5-13 (tab Webhooks)
- **Task code:** SCRUM-283 (Dang Ngoc Chau), commit `ee0d8b8` trên `feature/SCRUM-283-webhooks`
- **Trạng thái merge:** **chưa merge vào `dev`** (nhánh feature dựa trên `45bdfc1`)
- **Loại kiểm thử:** Kiểm thử mã nguồn (qa-wb)
- **Người thực hiện:** Phạm Hữu Đức
- **Ngày thực hiện:** 08/12/2026

## 1. Điều kiện chuẩn bị

1. Checkout `feature/SCRUM-283-webhooks` @ `ee0d8b8` vào worktree riêng để đọc diff và chạy unit test.
2. Supabase nhóm: đọc schema bảng thật bằng PostgREST OpenAPI (service role, chỉ đọc).

## 2. Danh sách test case

| ID | Nhóm | Tên test case | Điều kiện đầu vào | Các bước | Kết quả mong đợi | Kết quả thực tế | Trạng thái | Bằng chứng | Bug ID |
| :-- | :-- | :-- | :-- | :-- | :-- | :-- | :-- | :-- | :-- |
| TC-01 | Mã nguồn | Unit test của story chạy qua | `ee0d8b8` | 1. `cd backend && ./mvnw test`<br>2. `cd frontend && flutter test test/d5_13_webhooks_test.dart test/d5_13_api_keys_test.dart` | Test webhook đạt hết | Test webhook 12/12 đạt (`WebhookDispatcherTest` 3, `WebhookEventListenerTest` 1, `WebhookPayloadFormatterTest` 4, `WebhookServiceTest` 4); Flutter 3/3 đạt. Cả bộ: 587 test, 50 lỗi khởi tạo Spring context (`CxShieldProperties: No default constructor found`) ở các test `@SpringBootTest` có sẵn — commit SCRUM-283 không sửa config, lỗi thuộc gốc `45bdfc1`, `dev` hiện tại đã khác | **PASS** | `evidence/mvn-test-all-feature-283.txt`, `evidence/flutter-test-d5_13-feature-283.txt` | — |
| TC-02 | Mã nguồn | Mọi nhánh if/else, ngoại lệ có unit test | Đọc `WebhookService`, `WebhookDispatcher`, `WebhookSecretCipher` | Đối chiếu nhánh với test | Mỗi nhánh có test | Có test cho định dạng payload Slack / Lark / Discord / Call Center, retry 5xx, không retry 4xx, chống gửi trùng, listener. Thiếu: update giữ secret cũ, toggle, delete, 404 WEBHOOK_NOT_FOUND, header sai / header hệ thống, chưa cấu hình khoá mã hoá, khoá sai độ dài, gửi thử | **FAIL** | `evidence/mvn-test-all-feature-283.txt` | SCRUM-558 |
| TC-03 | Mã nguồn | Gọi API webhook thật (đúng, sai, thiếu quyền) | Backend chạy code SCRUM-283 | 1. `./mvnw spring-boot:run` trên nhánh feature<br>2. Gọi CRUD `/api/v1/businesses/{b}/branches/{br}/webhooks` | Có phản hồi để kiểm tra mã lỗi | Backend nhánh feature không khởi động (`CxShieldProperties: No default constructor found`, lỗi có sẵn ở gốc); code chưa có trên `dev` | **BLOCKED** | `evidence/backend-run-feature-283-FAIL.txt` | — |
| TC-04 | Dữ liệu | Schema bảng khớp với code | Supabase nhóm | 1. Đọc cột thật của `webhooks`, `webhook_deliveries`<br>2. So với `WebhookRepository` | Khớp | Bảng có sẵn schema cũ (platform, url, enabled, secret…), migration `CREATE TABLE IF NOT EXISTS` không có tác dụng. Thiếu: `webhooks` 7 cột, `webhook_deliveries` 8 cột | **FAIL** | `evidence/supabase-schema-diff.txt` | SCRUM-556 |
| TC-05 | Cấu hình | Khoá mã hoá secret cấu hình được qua `backend/.env` | `application.properties`, `.env.example` | 1. Tìm `cxshield.webhook.encryption-key` / `CXSHIELD_WEBHOOK_ENCRYPTION_KEY` | Có dòng mapping và biến mẫu như các khoá khác | Không có; đặt trong `.env` không map được → tạo webhook có secret trả 422 | **FAIL** | (review code) | SCRUM-557 |
| TC-06 | Bảo mật | Chống SSRF khi gửi webhook | `WebhookDispatcher`, `WebhookUrlValidator` | Đọc luồng tạo / sửa / gửi | URL được kiểm tra trước khi lưu và trước khi gửi; không theo redirect | Kiểm tra URL ở create, update và trước mỗi lần gửi; `setInstanceFollowRedirects(false)`; timeout 3s / 5s; chặn cấu hình header hệ thống (Host, Cookie, X-Forwarded-For…) | **PASS** | (review code) | — |
| TC-07 | Bảo mật | Không lộ secret / URL | `WebhookSecretCipher`, `WebhookService.toResponse` | Đọc code, tìm secret trong diff | Secret mã hoá, response không trả secret | AES-256-GCM, IV ngẫu nhiên; response chỉ có cờ có-secret; URL bị che (`maskUrl`); log chỉ in tên lớp ngoại lệ; diff không chứa secret | **PASS** | (review code) | — |
| TC-08 | Phân quyền | Chỉ OWNER / TECH_ADMIN cấu hình webhook | `WebhookService.requireAccess` | Đọc code | Kiểm tra vai trò | Giống API key: chỉ kiểm tra người gọi thấy chi nhánh (RLS), không kiểm tra vai trò. Chưa kiểm chứng được bằng gọi thật (TC-03) | **BLOCKED** | — | — |
| TC-09 | Logic | Retry tối đa 3 lần, không retry 4xx | `WebhookDispatcher.deliverSingle` | Đọc code + `WebhookDispatcherTest` | 3 lần với 5xx / lỗi mạng, dừng ngay với 4xx, ghi `webhook_deliveries` | Đúng; có test. Ghi chú: "Gửi thử" chạy đồng bộ, trường hợp xấu nhất ~25s (3 × (3s+5s) + backoff) nên giao diện chờ lâu | **PASS** | `evidence/mvn-test-all-feature-283.txt` | — |
| TC-10 | Mã nguồn | Frontend gọi đúng đường dẫn API | `webhooks_api.dart` | Đọc đường dẫn | Không lặp `/api/v1` | Truyền `/api/v1/...` trong khi ApiClient đã thêm → `/api/v1/api/v1/...` (giống SCRUM-554) | **FAIL** | (review code) | SCRUM-556 |
| TC-11 | Mã nguồn | Đặt tên, cấu trúc thư mục | Diff `ee0d8b8` | Đối chiếu với module có sẵn | Đúng quy ước | Package `webhook` + `dto`, migration `n5_e23_2_*.sql`, test đặt đúng chỗ. Chưa đối chiếu sheet Coding Conventions | **PASS** | — | — |

## 3. Tổng hợp

- **Tổng:** 11 — **PASS:** 5 — **FAIL:** 4 — **BLOCKED:** 2 — **NOT RUN:** 0
- **Bug:** SCRUM-556, SCRUM-557, SCRUM-558
