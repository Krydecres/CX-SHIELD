# Test Cases (Retest 14/12/2026) — SCRUM-315: [E6.3] Kiểm thử chức năng màn thu ngân đổi quà (M2-08)

- **Story cha**: SCRUM-139 (`[E6.3] Màn hình Đối soát & Xác nhận Đổi quà Thu ngân`)
- **Người thực hiện**: Dong Gun Lê Ngô (`qa-bb` — Retest sau khi dev fix Bug `SCRUM-602`)
- **Môi trường**: Nhánh `dev` (`fac0407`), Backend `http://localhost:8080`, Flutter Web `http://localhost:3000`, Supabase Postgres thật (`rpfuwnwanlbovozkykee`), tài khoản Chủ cơ sở thật `qa.donggun.s2b@cxshield.test` (`QA Retest Cafe`)
- **Thời gian thực hiện**: 14/12/2026 16:01–16:04 (GMT+7)

| Mã TC | Phân loại | Dữ liệu nhập | Kết quả mong đợi | Kết quả thực tế | Trạng thái | Bằng chứng |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| TC-BB-315-01 | Tải màn M2-08 | `QA Retest Cafe` (`/#/cashier`) | Hiển thị đầy đủ form đổi voucher & checkbox POS | Hiển thị đúng tên chi nhánh, ô nhập mã và 2 nút | **PASS** | `evidence/retest_tc03_valid_redeem_pass.png` |
| TC-BB-315-02 | Bỏ trống mã voucher | `voucherCode = ""` | Chặn submit, báo `"Vui lòng nhập hoặc quét mã voucher."` | Báo đỏ đúng thông báo, không gọi API lỗi | **PASS** | `evidence/retest_tc04_double_redeem_409.png` |
| TC-BB-315-03 | Luồng chính (Đổi voucher thật `ACTIVE`) | `voucherCode = "R8RHDFN753"` | HTTP `200 OK`, cập nhật `vouchers.status = USED` và ghi dòng mới trong `voucher_redemptions` | **PASS**: `200 OK` (`redemptionId=67f98720-aef2-4064-921a-0be63fdd764b`), UI hiện `"Đổi thành công: Tang tra dao retest 14/12."`, Postgres xác nhận đã ghi đúng -> **Đóng Bug `SCRUM-602`** | **PASS** | `evidence/retest_tc03_valid_redeem_pass.png`, `evidence/retest_db_supabase_redemptions_315.png` |
| TC-BB-315-04 | Mã voucher không tồn tại | `voucherCode = "INVALID-VOUCHER-999"` | HTTP `404 VOUCHER_NOT_FOUND` kèm thông báo mã không tồn tại | **FAIL**: Chặn đổi đúng nhưng RPC ném `RAISE EXCEPTION` (`P0001`) khiến API trả `502 UPSTREAM_ERROR` ("Không kết nối được cơ sở dữ liệu") -> **Bug `SCRUM-612`** | **FAIL** | `evidence/retest_tc02_invalid_404.png` |
| TC-BB-315-05 | Chống đổi trùng (Double redeem) | `voucherCode = "R8RHDFN753"` (lần 2) | HTTP `409 VOUCHER_ALREADY_REDEEMED`, không ghi bản ghi trùng | **FAIL (mã lỗi)**: Đã chặn đổi trùng ở DB (0 dòng trùng), nhưng RPC ném `P0001` -> trả `502 UPSTREAM_ERROR` thay vì `409` -> **Bug `SCRUM-612`** | **FAIL** | `evidence/retest_db_supabase_redemptions_315.png` |
