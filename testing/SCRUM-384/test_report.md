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
