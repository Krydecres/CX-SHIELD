# Test Report — SCRUM-315: [E6.3] Kiểm thử chức năng màn thu ngân đổi quà (M2-08)

## 1. Thông tin chung
- **Jira Task**: [SCRUM-315](https://nhom3qnu.atlassian.net/browse/SCRUM-315) (Story cha: [SCRUM-139](https://nhom3qnu.atlassian.net/browse/SCRUM-139))
- **Loại kiểm thử**: Kiểm thử chức năng thủ công trên ứng dụng chạy thật (`qa-bb`)
- **Người thực hiện**: Dong Gun Lê Ngô
- **Thời gian**: 12/12/2026 11:51–12:03 (GMT+7)
- **Môi trường**: Nhánh `dev` (`b913764`), Spring Boot `http://localhost:8080` + Flutter Web `http://localhost:3000` + Supabase Postgres thật (`rpfuwnwanlbovozkykee`)

## 2. Tổng hợp kết quả
| Chỉ số | Giá trị |
| :--- | :--- |
| Tổng số Test Case | **5** |
| Pass | **2** |
| Fail | **2** |
| Blocked | **1** |
| Tỷ lệ Pass | **40%** |
| Bug phát hiện | **1** ([SCRUM-602](https://nhom3qnu.atlassian.net/browse/SCRUM-602) — Priority: `Highest`) |

## 3. Phân tích lỗi nghiêm trọng phát hiện trên môi trường thật
- **Bug [SCRUM-602](https://nhom3qnu.atlassian.net/browse/SCRUM-602)** *(Gán cho Long Quốc Cường — `SCRUM-260`)*:
  - Khi bấm `Đổi voucher` trên M2-08 (dù mã không hợp lệ `INVALID-VOUCHER-999` hay mã thật đang `ACTIVE` trong Postgres `3YJHHYCHJS`), API `POST /api/v1/businesses/{id}/voucher-redemptions` luôn trả về **`HTTP 502 UPSTREAM_ERROR`** (`"Không kết nối được cơ sở dữ liệu, vui lòng thử lại."`).
  - **Nguyên nhân gốc**: `VoucherRedemptionService.java:35-38` gọi hàm RPC **5 tham số** `redeem_voucher(p_business_id, p_branch_id, p_voucher_code, p_table_gift, p_method)`, nhưng kiểm tra `pg_proc` trên Supabase Postgres thật hiện chỉ có hàm cũ **4 tham số** `redeem_voucher(uuid, uuid, text, boolean)` -> PostgreSQL lỗi `42883: function redeem_voucher(...) does not exist`.
  - **Khắc phục**: Apply file migration `database/n6_e6_3_voucher_redemptions.sql` (dòng 222) lên Supabase Postgres thật của nhóm.

## 4. Danh mục bằng chứng (`testing/SCRUM-315/evidence/`)
- `tc01_cashier_loaded.png` — Màn M2-08 hiển thị đúng chi nhánh.
- `tc02_cashier_invalid_code.png` — Nhập `INVALID-VOUCHER-999` trả 502 thay vì 404.
- `tc03_cashier_valid_redeem_502.png` — Nhập mã thật `3YJHHYCHJS` (ACTIVE) bị 502 UPSTREAM_ERROR.
- `tc04_cashier_empty_validation.png` — Validation bỏ trống mã voucher PASS.
- `db_supabase_redemptions_315.png` — Đối chiếu `public.vouchers` (`3YJHHYCHJS` vẫn `ACTIVE`) & `public.voucher_redemptions` (trống).

## 5. Kết luận
- **KHÔNG ĐẠT / BỊ CHẶN (2 PASS / 2 FAIL / 1 BLOCKED)** — Chuyển trạng thái Jira `SCRUM-315` sang **`Blocked`** chờ áp dụng migration `n6_e6_3_voucher_redemptions.sql` (Bug `SCRUM-602`) để retest.
