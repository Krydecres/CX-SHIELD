# Test Report — SCRUM-384: [E23.2] Kiểm thử chức năng webhook gửi sự kiện ra ngoài

## 1. Mục tiêu và phạm vi

Kiểm tra tab Webhooks màn D5-13 theo user story SCRUM-177: tạo / sửa / bật tắt / xoá webhook, gửi thử, phát sinh sự kiện `new_review`, `one_star_alert`, `voucher_used`, lịch sử gửi, retry.

## 2. Tổng hợp

| Tổng | PASS | FAIL | BLOCKED | NOT RUN | Bug |
| :-: | :-: | :-: | :-: | :-: | :-: |
| 10 | 0 | 0 | 10 | 0 | 0 mới |

## 3. Lý do BLOCKED

1. Chưa đủ điều kiện bắt đầu (mục 10.1): `feature/SCRUM-283-webhooks` (commit `ee0d8b8`) **chưa merge vào `dev`**, trong khi kiểm thử chức năng phải chạy trên code đã gộp vào `dev`.
2. Kể cả khi merge, bảng `webhooks`, `webhook_deliveries` trên Supabase lệch schema với code (SCRUM-556) và khoá mã hoá secret chưa cấu hình được (SCRUM-557), luồng chính sẽ lỗi.

## 4. Kết luận

**Chưa bắt đầu được.** Task chuyển **Blocked**, bị chặn bởi: merge SCRUM-283 vào dev, SCRUM-556, SCRUM-557. 10 test case đã thiết kế sẵn trong `test_cases.md`.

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
| Tab Webhooks | — | **PASS** | Hiện danh sách, lịch sử gửi | evidence/retest-13-12/a_tab-webhooks.jpg |
| URL http:// bị từ chối | — | **PASS** | "Webhook URL phải là địa chỉ https hợp lệ." (hộp thoại tự đóng, mất dữ liệu đã nhập — Low) | evidence/retest-13-12/PASS_b_tu-choi-http.jpg |
| Tạo webhook https hợp lệ | SCRUM-556 | **FAIL** | "Không kết nối được cơ sở dữ liệu" — url NOT NULL | evidence/retest-13-12/FAIL_c_tao-webhook-loi.jpg |
| Gửi sự kiện tới Slack/Lark/Discord | — | **BLOCKED** | Không tạo được webhook | — |

**Kết luận:** Chưa đạt: SCRUM-556. Task giữ Blocked.

## Kiểm thử lại trên dev ngày 15/12/2026 (lần 3, sau khi Châu báo đã sửa)

- Môi trường: dev @ dbed074 (gồm PR #64 sửa migration webhook), backend thật cổng 8080 + Supabase nhóm, web cổng 3000, tài khoản OWNER Krydecres Stores.
- CSDL: bảng `customer_segments` đã có `branch_id`…, hai cột cũ `webhooks.url`, `webhook_deliveries.event` đã hết NOT NULL (migration đã được chạy trước khi kiểm thử, tester không chạy thêm).
- Unit test: backend 894/894, Flutter 446/446 đạt.
| TC | Nội dung | Kết quả |
|---|---|---|
| TC-01 | Tạo webhook Slack tới https://example.com/cx-shield-qa | PASS – `evidence/retest-15-12/TC-01_PASS_tao-webhook.jpg` |
| TC-02 | URL trỏ về mạng nội bộ (https://localhost/hook) bị chặn 422, báo tiếng Việt | PASS – `TC-02_PASS_chan-url-noi-bo.jpg` |
| TC-03 | Gửi thử → lịch sử ghi `new_review · FAILED (HTTP 405)` (example.com từ chối POST – đúng như dự kiến) | PASS – `TC-03_PASS_gui-thu-va-lich-su.jpg` |
| TC-04 | Tắt webhook (có xác nhận) → "Đang tắt" | PASS – `TC-04_PASS_tat-webhook.jpg` |
| TC-05 | Xoá webhook → vẫn còn trong danh sách, CSDL chỉ đổi is_active=false | **FAIL – SCRUM-613** – `TC-05_FAIL_*` |
| TC-06 | Gửi thành công tới kênh thật (Slack/Discord) | BLOCKED – nhóm chưa có webhook Slack/Discord thử |

Kết luận: chưa đạt 10.2 (SCRUM-613 Medium mở). Dữ liệu thử đã xoá khỏi Supabase.

## Kiểm thử lại trên dev ngày 15/12/2026 (chiều, sau khi Châu báo đã sửa SCRUM-613)

- dev @ 8385c7e (gồm PR #73). Unit test backend 904/904 (thêm WebhookRepositoryTest), Flutter 448/448.
| TC | Nội dung | Kết quả |
|---|---|---|
| TC-05 | Tạo webhook, gửi thử, bấm Xóa → webhook và lịch sử gửi biến mất; CSDL còn 0 dòng webhooks / webhook_deliveries | **PASS** – `evidence/retest-15-12-chieu/` |
| TC-06 | Gửi thành công tới kênh thật | BLOCKED (nhóm chưa có webhook Slack/Discord thử – không phải lỗi code) |

Kết luận: không còn bug mở → **đạt 10.2**, chuyển Done.
