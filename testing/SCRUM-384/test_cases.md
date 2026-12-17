# Test Cases — SCRUM-384: [E23.2] Kiểm thử chức năng webhook gửi sự kiện ra ngoài

- **Story:** SCRUM-177 [E23.2] Cấu hình Outbound Webhook Đa sự kiện — màn D5-13 (tab Webhooks)
- **Task code:** SCRUM-283, commit `ee0d8b8` — **chưa merge vào `dev`**
- **Loại kiểm thử:** Kiểm thử chức năng (qa-bb, thủ công trên ứng dụng chạy từ `dev`)
- **Người thực hiện:** Phạm Hữu Đức
- **Ngày lập:** 08/12/2026

## 1. Điều kiện bắt đầu (mục 10.1 Test Plan) — CHƯA ĐỦ

| Điều kiện | Trạng thái |
| :-- | :-- |
| Task code In Review, có comment kết quả | Đạt (comment ngày 02/12/2026) |
| Code đã merge vào `dev`, CI xanh | **Chưa** — `feature/SCRUM-283-webhooks` chưa có trong `dev` |
| Unit test của người code | Đạt (12 test backend, 3 test Flutter) |

Ngoài ra bảng Supabase lệch schema (SCRUM-556) nên luồng chính sẽ lỗi kể cả khi đã merge. Test case dưới đây được thiết kế sẵn, chạy khi đủ điều kiện.

## 2. Chuẩn bị khi chạy

- Backend + web chạy từ `dev`, đăng nhập OWNER.
- Endpoint nhận thử: một Discord / Slack Incoming Webhook của nhóm (kênh thử) và một URL generic HTTP POST nhận được request (ví dụ webhook.site).
- Đặt `CXSHIELD_WEBHOOK_ENCRYPTION_KEY` (Base64 32 byte) theo hướng dẫn sau khi SCRUM-557 được sửa.

## 3. Danh sách test case

| ID | Nhóm | Tên test case | Điều kiện đầu vào | Các bước | Kết quả mong đợi | Kết quả thực tế | Trạng thái | Bằng chứng | Bug ID |
| :-- | :-- | :-- | :-- | :-- | :-- | :-- | :-- | :-- | :-- |
| TC-01 | Chức năng | Tạo webhook Discord nhận sự kiện `new_review` | Có URL Discord kênh thử | 1. Mở D5-13 → tab Webhooks<br>2. Thêm webhook: tên, nền tảng Discord, URL, chọn `new_review`<br>3. Lưu | Webhook hiện trong danh sách, URL bị che, trạng thái Bật; bảng `webhooks` thêm 1 dòng | Chưa chạy: code chưa merge vào dev; SCRUM-556 | **BLOCKED** | — | SCRUM-556 |
| TC-02 | Chức năng | Gửi thử webhook | Có webhook TC-01 | 1. Bấm **Gửi thử** | Kênh Discord nhận tin; lịch sử gửi có dòng SUCCESS, mã 2xx | như trên | **BLOCKED** | — | SCRUM-556 |
| TC-03 | Chức năng | Đánh giá mới phát sinh sự kiện `new_review` | Webhook bật `new_review` | 1. Quét QR chi nhánh, gửi đánh giá 5 sao<br>2. Xem kênh nhận và lịch sử gửi | Kênh nhận tin trong vài giây kèm số sao, chi nhánh; `webhook_deliveries` có 1 dòng SUCCESS | như trên | **BLOCKED** | — | SCRUM-556 |
| TC-04 | Giá trị biên | Đánh giá 1 sao phát sinh `one_star_alert`, 2 sao thì không | Webhook chỉ bật `one_star_alert` | 1. Gửi đánh giá 1 sao<br>2. Gửi đánh giá 2 sao | Chỉ đánh giá 1 sao tạo delivery | như trên | **BLOCKED** | — | SCRUM-556 |
| TC-05 | Chức năng | Dùng voucher phát sinh `voucher_used` | Webhook bật `voucher_used`, có voucher hợp lệ | 1. Thu ngân đổi voucher ở M2-08 | Kênh nhận tin voucher_used, lịch sử có dòng SUCCESS | như trên | **BLOCKED** | — | SCRUM-556 |
| TC-06 | Chuyển trạng thái | Tắt webhook thì không gửi nữa | Webhook đang bật | 1. Tắt webhook<br>2. Gửi đánh giá mới | Không có delivery mới; bật lại thì gửi tiếp | như trên | **BLOCKED** | — | SCRUM-556 |
| TC-07 | Luồng sai | URL nội bộ / không hợp lệ bị từ chối | — | 1. Thêm webhook URL `http://localhost:8080/x` hoặc `abc` | Báo lỗi tiếng Việt, không lưu | như trên | **BLOCKED** | — | SCRUM-556 |
| TC-08 | Luồng sai | Endpoint trả 500 thì retry 3 lần rồi FAILED | URL generic trả 500 | 1. Gửi thử | Lịch sử: FAILED, số lần thử 3, mã 500 | như trên | **BLOCKED** | — | SCRUM-556 |
| TC-09 | Luồng sai | Không chọn sự kiện nào | — | 1. Thêm webhook, bỏ chọn hết sự kiện, Lưu | Chặn lưu, báo "Phải chọn ít nhất một sự kiện." | như trên | **BLOCKED** | — | SCRUM-556 |
| TC-10 | Giao diện | Tab Webhooks trên điện thoại 375×812 | — | 1. Mở D5-13 tab Webhooks ở chế độ điện thoại | Form và danh sách hiển thị đủ, không tràn | như trên (lưu ý SCRUM-555 cùng trang) | **BLOCKED** | — | SCRUM-556, SCRUM-555 |

## 4. Tổng hợp

- **Tổng:** 10 (luồng sai: TC-07, TC-08, TC-09) — **PASS:** 0 — **FAIL:** 0 — **BLOCKED:** 10 — **NOT RUN:** 0
- **Bị chặn bởi:** code SCRUM-283 chưa merge vào `dev`; SCRUM-556, SCRUM-557
