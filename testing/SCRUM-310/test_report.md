# Test Report — SCRUM-310: [E6.1] Kiểm thử chức năng cấu hình quà tri ân (D3-12)

## 1. Thông tin chung
- **Jira Task**: [SCRUM-310](https://nhom3qnu.atlassian.net/browse/SCRUM-310) (Story cha: [SCRUM-137](https://nhom3qnu.atlassian.net/browse/SCRUM-137))
- **Loại kiểm thử**: Kiểm thử chức năng thủ công trên ứng dụng chạy thật (`qa-bb` — Black-Box Functional Retest)
- **Người thực hiện**: Dong Gun Lê Ngô
- **Thời gian**: 12/12/2026 11:50–12:02 (GMT+7)
- **Môi trường**: Nhánh `dev` (`b913764`), Spring Boot `http://localhost:8080` + Flutter Web `http://localhost:3000` + Supabase Postgres thật (`rpfuwnwanlbovozkykee`)

## 2. Tổng hợp kết quả
| Chỉ số | Giá trị |
| :--- | :--- |
| Tổng số Test Case | **5** |
| Pass | **5** |
| Fail | **0** |
| Blocked | **0** |
| Tỷ lệ Pass | **100%** |
| Bug mới phát hiện | **0** |
| Bug cũ đã Retest & đóng | **1** ([SCRUM-567](https://nhom3qnu.atlassian.net/browse/SCRUM-567) -> `Done`) |

## 3. Nhận xét & Đối chiếu dữ liệu thật
- Đã giải quyết hoàn toàn trạng thái `Blocked` trước đó sau khi cấu hình `.env` JDBC + `JWT_SECRET` chuẩn của nhóm và đăng nhập thành công bằng tài khoản Chủ cơ sở thật (`qa.donggun.s2@cxshield.test`).
- Màn D3-12 (`/promotions`) kiểm tra đầy đủ validation trường bắt buộc (`Tên quà`, `Phần trăm giảm (%)`), lưu thành công bản ghi thật vào `public.rewards` (`id=98de5063-d885-46d7-a1a8-0a9c57a57e15`) và đồng bộ ngay luồng khách hàng vãng lai quét mã QR `MC-BAN712` -> chấm 5 sao -> nhận voucher thật `3YJHHYCHJS` trong `public.vouchers`.
- Đã kiểm thử lại và đóng Bug [SCRUM-567](https://nhom3qnu.atlassian.net/browse/SCRUM-567) (`Done`).

## 4. Danh mục bằng chứng (`testing/SCRUM-310/evidence/`)
- `00_logged_in_dashboard.png` — Đăng nhập tài khoản Chủ cơ sở thật `QA Shield Cafe`.
- `tc01_d3_12_initial.png` — Màn D3-12 tải danh sách quà ban đầu.
- `tc02_d3_12_validation.png` — Thông báo lỗi validation khi bỏ trống trường bắt buộc.
- `tc03_d3_12_created.png` — Lưu thành công quà `"Tặng 1 ly trà đào QA 12/12"` (`15%`, SL `50`).
- `tc04_guest_received_configured_reward.png` — Khách vãng lai hoàn thành khảo sát nhận đúng quà đã cấu hình.
- `db_supabase_rewards_310.png` — Đối chiếu dòng dữ liệu thật trong bảng `public.rewards` trên Supabase Postgres.

## 5. Kết luận
- **ĐẠT (PASS 5/5)** — Chuyển trạng thái Jira `SCRUM-310` từ `Blocked` sang **`In Review`**.
