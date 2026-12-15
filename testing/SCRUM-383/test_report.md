# Test Report — SCRUM-383: [E23.2] Kiểm thử mã nguồn webhook gửi sự kiện ra ngoài

## 1. Mục tiêu và phạm vi

Kiểm tra logic, unit test, bảo mật, cấu hình và dữ liệu của chức năng Outbound Webhook (story SCRUM-177, task code SCRUM-283, commit `ee0d8b8` trên `feature/SCRUM-283-webhooks`). Code **chưa merge vào `dev`**, nên phần này kiểm thử trên nhánh feature.

## 2. Môi trường

| Thành phần | Cấu hình |
| :-- | :-- |
| Mã nguồn | `feature/SCRUM-283-webhooks` @ `ee0d8b8` |
| Backend | Java 21.0.12 (chỉ chạy unit test; backend không khởi động được) |
| Frontend | Flutter 3.47.3 (`flutter test`) |
| CSDL | Supabase nhóm, đọc schema qua PostgREST OpenAPI |

## 3. Tổng hợp

| Tổng | PASS | FAIL | BLOCKED | NOT RUN | Bug |
| :-: | :-: | :-: | :-: | :-: | :-: |
| 11 | 5 | 4 | 2 | 0 | 3 |

Unit test: test webhook 12/12 đạt, Flutter 3/3 đạt.

## 4. Kết quả theo nhóm

| Nhóm | Kết quả |
| :-- | :-- |
| Unit test | Test của story đạt; thiếu nhiều nhánh (SCRUM-558) |
| Dữ liệu | Bảng `webhooks`, `webhook_deliveries` trên Supabase lệch schema (SCRUM-556) |
| Cấu hình | Khoá mã hoá secret không cấu hình được qua `.env` (SCRUM-557) |
| Bảo mật | Đạt: chống SSRF, không theo redirect, secret AES-256-GCM, URL bị che |
| Frontend | `webhooks_api.dart` lặp `/api/v1` (ghi chung SCRUM-556) |
| Gọi API thật | BLOCKED: backend nhánh feature không khởi động, code chưa có trên dev |

## 5. Danh sách bug

| Mã | Tiêu đề | Mức độ | Trạng thái |
| :-- | :-- | :-- | :-- |
| SCRUM-556 | Bảng webhooks, webhook_deliveries lệch schema; webhooks_api.dart gọi sai /api/v1/api/v1 | Highest | To Do |
| SCRUM-557 | Khoá CXSHIELD_WEBHOOK_ENCRYPTION_KEY không khai báo trong application.properties / .env.example | Medium | To Do |
| SCRUM-558 | Unit test chưa phủ hết nhánh xử lý của API key và webhook | Low | To Do |

## 6. Kết luận

**Chưa đạt.** Còn 1 bug Highest (SCRUM-556). Đề nghị dev sửa SCRUM-556, SCRUM-557, merge `feature/SCRUM-283-webhooks` vào `dev` (CI xanh), sau đó chạy lại TC-03, TC-04, TC-08, TC-10 bằng gọi API thật.

## Kiểm thử lại trên dev ngày 11/12/2026 (sau khi Châu báo đã code xong)

- **Mã nguồn:** `dev` @ `b682641`. Code webhook (SCRUM-283) **chỉ có trên nhánh `feature/SCRUM-283-webhooks`** (commit `ee0d8b8` ngày 02/12), **chưa bao giờ merge vào `dev`** (nhánh đi trước dev 35 commit, đi sau 184 commit). Theo mục 10.1 Test Plan chưa đủ điều kiện bắt đầu kiểm thử.

| Test case | Bug | Kết quả | Ghi chú | Bằng chứng |
| :-- | :-- | :-- | :-- | :-- |
| Toàn bộ | SCRUM-556, 557 | **BLOCKED** | Code webhook chưa merge vào dev nên không kiểm thử lại được | — |

**Kết luận:** **Chưa đạt / BLOCKED.** Chờ Châu merge `feature/SCRUM-283-webhooks` vào dev và sửa SCRUM-556, 557. Task giữ trạng thái Blocked.

## Kiểm thử lại trên dev ngày 13/12/2026 (lần 2, sau khi Châu báo đã sửa)

- **Mã nguồn:** `dev` @ `fac0407`. Châu đã đưa lên dev commit `05ec673` (sửa SCRUM-553, 555, 556, 557, 558, 559) và code webhook SCRUM-283 (`b7437b3`).
- Migration `n5_e23_1_api_keys.sql`, `n5_e23_2_webhooks.sql` chưa ai chạy trên Supabase; tester chạy theo đồng ý của Phạm Hữu Đức. `n4_e9_2_customer_segments.sql` vẫn chưa chạy.
- Backend thật (JDBC, `.env` mới), web cổng 3000. Unit test backend 912/912, Flutter 442/442.

| Mục | Bug | Kết quả | Ghi chú | Bằng chứng |
| :-- | :-- | :-- | :-- | :-- |
| Code webhook đã vào dev | — | **PASS** | WebhookService, Dispatcher, UrlValidator; 32 unit test đạt | ../SCRUM-380/evidence/retest-13-12/migration-va-log.txt |
| Schema webhooks / webhook_deliveries | SCRUM-556 | **FAIL** | Migration chỉ ADD COLUMN; cột cũ url, event vẫn NOT NULL → không tạo được webhook | ../SCRUM-380/evidence/retest-13-12/migration-va-log.txt |

**Kết luận:** Còn SCRUM-556. Task giữ Blocked.

## Kiểm thử lại trên dev ngày 15/12/2026 (lần 3, sau khi Châu báo đã sửa)

- Môi trường: dev @ dbed074 (gồm PR #64 sửa migration webhook), backend thật cổng 8080 + Supabase nhóm, web cổng 3000, tài khoản OWNER Krydecres Stores.
- CSDL: bảng `customer_segments` đã có `branch_id`…, hai cột cũ `webhooks.url`, `webhook_deliveries.event` đã hết NOT NULL (migration đã được chạy trước khi kiểm thử, tester không chạy thêm).
- Unit test: backend 894/894, Flutter 446/446 đạt.
- SCRUM-556: **ĐẠT** → Done. Migration mới bỏ NOT NULL ở cột cũ; tạo webhook ghi đúng `endpoint_url`, `target_type`, `events`, `url` = null; delivery ghi `event_type`, `status`, `http_status`, `attempt_count`.
- Unit test webhook: WebhookServiceTest 7, WebhookDispatcherTest 3, WebhookPayloadFormatterTest 4, WebhookEventListenerTest 1, WebhookUrlValidatorTest 17 – đạt.
- **Bug mới SCRUM-613** (Medium, gán Châu): `WebhookRepository.deleteWebhook` chỉ `update … is_active = false`, giống nút Tắt; `findByBranch` không lọc dòng đã xoá.
- Kết luận: chưa đạt 10.2 – còn SCRUM-613 (Medium) mở, cần nhóm đồng ý chuyển sang sprint sau. Giữ Blocked.

## Kiểm thử lại trên dev ngày 15/12/2026 (chiều, sau khi Châu báo đã sửa SCRUM-613)

- dev @ 8385c7e (gồm PR #73). Unit test backend 904/904 (thêm WebhookRepositoryTest), Flutter 448/448.
- SCRUM-613: ✅ đạt – `WebhookRepository.deleteWebhook` xoá `webhook_deliveries` rồi `delete from webhooks` (có điều kiện business_id, branch_id).
- Không còn bug mở cho E23.2 → **đạt điều kiện kết thúc (10.2)**, chuyển Done.
