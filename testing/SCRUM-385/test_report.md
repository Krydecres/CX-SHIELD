# Test Report — SCRUM-385: [E23.2] Kiểm thử tự động webhook gửi sự kiện ra ngoài

- **Story:** SCRUM-177 [E23.2] — **Task code:** SCRUM-283 (Dang Ngoc Chau)
- **Người thực hiện:** Phạm Hữu Đức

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
| Script tự động webhook | — | **BLOCKED** | Chưa tạo được webhook (SCRUM-556) nên chưa viết script nhóm B; nhóm A sẽ viết khi bug được sửa | — |

**Kết luận:** Task giữ Blocked.

## Kiểm thử lại trên dev ngày 15/12/2026 (lần 3, sau khi Châu báo đã sửa)

- Môi trường: dev @ dbed074 (gồm PR #64 sửa migration webhook), backend thật cổng 8080 + Supabase nhóm, web cổng 3000, tài khoản OWNER Krydecres Stores.
- CSDL: bảng `customer_segments` đã có `branch_id`…, hai cột cũ `webhooks.url`, `webhook_deliveries.event` đã hết NOT NULL (migration đã được chạy trước khi kiểm thử, tester không chạy thêm).
- Unit test: backend 894/894, Flutter 446/446 đạt.
- Viết mới `e2e/scrum_283_webhooks.spec.js`: nhóm A TC-01..06 (401 khi chưa đăng nhập cho danh sách / tạo / lịch sử / gửi thử, token giả mạo 401, không lộ lỗi kỹ thuật) – chạy được trong CI; nhóm B TC-07..13 (URL http, URL nội bộ, bỏ trống tên/sự kiện, sự kiện lạ, tạo → gửi thử → lịch sử → xoá) – cần API_TOKEN/BUSINESS_ID/BRANCH_ID.
- Kết quả trên backend thật, 3 lần: nhóm A 6/6 pass mỗi lần; nhóm B skip (không có token tài khoản thử).
- Đã thêm script vào `.github/workflows/smoke-test.yml`.
- Kết luận: chưa đạt 10.2 (SCRUM-613 Medium mở; nhóm B chưa chạy được vì chưa có tài khoản thử). Giữ Blocked.

## Kiểm thử lại trên dev ngày 15/12/2026 (chiều, sau khi Châu báo đã sửa SCRUM-613)

- dev @ 8385c7e (gồm PR #73). Unit test backend 904/904 (thêm WebhookRepositoryTest), Flutter 448/448.
- Ca TC-13 (xoá webhook trả 204) khớp hành vi mới. Nhóm A 6/6 pass trong CI (PR #70).
- Kết luận: **đạt 10.2**, chuyển Done. Nhóm B chạy khi nhóm có tài khoản thử.
