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
