# Test Cases — SCRUM-385: [E23.2] Kiểm thử tự động webhook gửi sự kiện ra ngoài

- **Story:** SCRUM-177 [E23.2] Outbound Webhook — task code SCRUM-283, commit `ee0d8b8` (**chưa merge vào `dev`**)
- **Loại kiểm thử:** Kiểm thử tự động (qa-auto) — API backend bằng Playwright
- **Script dự kiến:** `e2e/scrum_283_webhooks.spec.js` (viết khi code có trên `dev`)
- **Người thực hiện:** Phạm Hữu Đức
- **Ngày lập:** 08/12/2026

## 1. Vì sao chưa có script

- Không có môi trường nào chạy được code SCRUM-283: `dev` chưa có code; backend trên nhánh feature không khởi động (xem `../SCRUM-383/evidence/backend-run-feature-283-FAIL.txt`).
- Script đặt trên `dev` lúc này sẽ gọi endpoint chưa tồn tại: ca "chưa đăng nhập → 401" vẫn xanh dù không có code, cho kết quả sai lệch.

## 2. Test case tự động đã thiết kế

| ID | Nhóm | Tên test case | Điều kiện đầu vào | Các bước | Kết quả mong đợi | Kết quả thực tế | Trạng thái | Bằng chứng | Bug ID |
| :-- | :-- | :-- | :-- | :-- | :-- | :-- | :-- | :-- | :-- |
| TC-01 | Tự động (luồng sai) | API webhook khi chưa đăng nhập | — | `GET .../webhooks` không JWT | 401 | Chưa chạy | **BLOCKED** | — | — |
| TC-02 | Tự động | Tạo webhook Call Center, response không lộ secret, URL bị che | Token OWNER | `POST .../webhooks` có `authSecret` | 201, không có trường secret, có cờ có-secret, `endpointUrl` dạng `https://host/***` | Chưa chạy | **BLOCKED** | — | SCRUM-556, SCRUM-557 |
| TC-03 | Tự động (luồng sai) | Sự kiện không hợp lệ | Token OWNER | `POST` với `events: ["abc"]` | 422 `INVALID_WEBHOOK_EVENT` | Chưa chạy | **BLOCKED** | — | SCRUM-556 |
| TC-04 | Tự động (luồng sai) | Header xác thực là header hệ thống | Token OWNER | `POST` Call Center `authHeaderName: "Cookie"` | 422 `INVALID_AUTH_HEADER` | Chưa chạy | **BLOCKED** | — | SCRUM-556 |
| TC-05 | Tự động (luồng sai) | URL nội bộ bị chặn (SSRF) | Token OWNER | `POST` `endpointUrl: http://127.0.0.1:8080/x` | 4xx, không lưu | Chưa chạy | **BLOCKED** | — | SCRUM-556 |
| TC-06 | Tự động | Bật / tắt / xoá webhook | Token OWNER, webhook TC-02 | `POST /toggle`, `DELETE` | 200 / 204, gọi lại 404 | Chưa chạy | **BLOCKED** | — | SCRUM-556 |
| TC-07 | Tự động | Lịch sử gửi sau "Gửi thử" | Token OWNER, endpoint thử | `POST /{id}/test` rồi `GET /deliveries` | Có dòng mới, status SUCCESS hoặc FAILED kèm mã | Chưa chạy | **BLOCKED** | — | SCRUM-556 |

## 3. Tổng hợp

- **Tổng:** 7 (luồng sai: 4) — **PASS:** 0 — **FAIL:** 0 — **BLOCKED:** 7 — **NOT RUN:** 0
- **Bị chặn bởi:** merge SCRUM-283 vào `dev`, SCRUM-556, SCRUM-557

## 4. Kết luận

Task chuyển **Blocked**. Viết `e2e/scrum_283_webhooks.spec.js` theo bảng trên ngay khi code có trên `dev`, chạy 3 lần ổn định rồi đưa vào CI.
