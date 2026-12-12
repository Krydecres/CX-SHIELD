# Test Report — SCRUM-375: [E9.2] Kiểm thử chức năng danh sách khách hàng phân nhóm (D4-09)

## 1. Thông tin chung
- **Jira Task**: [SCRUM-375](https://nhom3qnu.atlassian.net/browse/SCRUM-375) (Story cha: [SCRUM-147](https://nhom3qnu.atlassian.net/browse/SCRUM-147))
- **Loại kiểm thử**: Kiểm thử chức năng thủ công trên ứng dụng chạy thật (`qa-bb`)
- **Người thực hiện**: Dong Gun Lê Ngô
- **Thời gian**: 12/12/2026 11:51–12:02 (GMT+7)
- **Môi trường**: Nhánh `dev` (`b913764`), Spring Boot `http://localhost:8080` + Flutter Web `http://localhost:3000` + Supabase Postgres thật (`rpfuwnwanlbovozkykee`)

## 2. Tổng hợp kết quả
| Chỉ số | Giá trị |
| :--- | :--- |
| Tổng số Test Case | **4** |
| Pass | **0** |
| Fail | **2** |
| Blocked | **2** |
| Tỷ lệ Pass | **0%** |
| Bug phát hiện | **1** ([SCRUM-603](https://nhom3qnu.atlassian.net/browse/SCRUM-603) — Priority: `Highest`) |

## 3. Phân tích lỗi nghiêm trọng phát hiện trên môi trường thật
- **Bug [SCRUM-603](https://nhom3qnu.atlassian.net/browse/SCRUM-603)** *(Gán cho Dang Ngoc Chau — `SCRUM-280`)*:
  - Khi mở màn `D4-09: Khách hàng phân nhóm` (`/#/customers/segments`), cả 2 tab `Promoters` và `Detractors` đều trả về **`HTTP 502 UPSTREAM_ERROR`** (`"Không kết nối được cơ sở dữ liệu, vui lòng thử lại."`).
  - **Nguyên nhân gốc**: `CustomerSegmentRepository.java:24-28` truy vấn `SELECT * FROM customer_segments WHERE ... branch_id = ... AND segment::text = ... ORDER BY last_interaction_at DESC`, nhưng đối chiếu `information_schema.columns` trên Supabase Postgres thật cho thấy bảng `public.customer_segments` hiện chỉ có 6 cột schema cũ `(id, business_id, name, rule, created_at, updated_at)` -> PostgreSQL lỗi `42703: column "branch_id" does not exist`.
  - **Khắc phục**: Apply migration `database/n4_e9_2_customer_segments.sql` (ALTER TABLE bổ sung các cột bị thiếu) lên Supabase Postgres thật của nhóm.

## 4. Danh mục bằng chứng (`testing/SCRUM-375/evidence/`)
- `tc01_segments_loaded.png` — Tab `Promoters` lỗi `502` hiển thị banner đỏ.
- `tc02_segments_detractors_502.png` — Tab `Detractors` lỗi `502` hiển thị banner đỏ.
- `db_supabase_customer_segments_375.png` — Đối chiếu `information_schema.columns` của bảng `public.customer_segments` trên Supabase Postgres thật (chỉ có 6 cột cũ).

## 5. Kết luận
- **KHÔNG ĐẠT / BỊ CHẶN (0 PASS / 2 FAIL / 2 BLOCKED)** — Chuyển trạng thái Jira `SCRUM-375` sang **`Blocked`** chờ áp dụng migration `n4_e9_2_customer_segments.sql` (Bug `SCRUM-603`) để retest.
