# E36.2 / SCRUM-479 (D6-11) — Doanh thu & chỉ số tăng trưởng SaaS

Màn hình console dành cho **Nhà quản lý nền tảng** (`PLATFORM_ADMIN`): theo dõi
MRR, số cơ sở mới, tỷ lệ rời bỏ và ARPU **theo tháng**, tách **theo gói** và
**theo kênh bán**.

## 1. Chạy migration (bắt buộc một lần)

Dán `database/n6_e36_2_saas_metrics.sql` vào Supabase → SQL Editor → Run.

File tạo:

- `platform_sales_channels` — bảng riêng của N6 lưu kênh bán gán cho từng cơ sở.
- `saas_metrics_monthly` — view chỉ số SaaS theo tháng/gói/kênh.
- RLS bật, **không policy**: chỉ backend service role đọc/ghi.

> **Vì sao tạo bảng riêng?** Toàn bộ workbook (Backlog F82, Phân công CSDL E96)
> chỉ ghi chữ “tách theo kênh bán”, không định nghĩa cột nào trong
> `subscriptions`, `payments`, `businesses` hay `plans` mang nghĩa này. Để không
> đụng schema của Người 5, N6 lưu kênh bán ở bảng riêng và để chính màn D6-11
> gán. Mặc định là `DIRECT` (Trực tiếp).

Chạy lại file không đổi dữ liệu đã gán (`ON CONFLICT DO NOTHING`).

## 2. Dữ liệu nền và công thức

Backend **đọc trực tiếp** bảng của E8.x, không đọc view, để console vẫn chạy khi
migration N6 chưa apply:

| Chỉ số | Cách tính |
|---|---|
| MRR | `payments.amount` quy về tháng: `MONTHLY / 1`, `QUARTERLY / 3`, `YEARLY / 12`; `LIFETIME` không tính. Chỉ lấy payment có `paid_at` hoặc `status` là `PAID/SUCCESS/COMPLETED`. `PENDING` bị bỏ qua. |
| Cơ sở mới | `businesses.created_at` rơi đúng tháng. |
| Rời bỏ | `subscriptions.end_date` trong tháng với status `CANCELLED/EXPIRED/CHURNED`, hoặc `businesses.status = SUSPENDED` và `updated_at` trong tháng. |
| Churn rate | `churned / (churned + active) × 100`, làm tròn 2 chữ số. |
| ARPU | `MRR / số cơ sở còn hoạt động cuối tháng`. |

Gói lấy từ subscription mới nhất của từng cơ sở; nếu không có thì `Chưa có gói`.
Kênh lấy từ `platform_sales_channels`, mặc định `DIRECT`.

> Hiện trên môi trường thật: `subscriptions` đang **0 dòng** và 2 payment có
> `status = PENDING`, `paid_at = NULL`. Vì vậy MRR/ARPU sẽ hiện **0** cho tới khi
> có thanh toán thật được đánh dấu đã thanh toán. Đây là dữ liệu đúng, không phải lỗi.

## 3. API

| Method | Path | Mô tả |
|---|---|---|
| GET | `/api/v1/platform/saas-metrics?months=3\|6\|12` | Tổng hợp tháng hiện tại + bảng chi tiết + breakdown theo gói/kênh. Mặc định 6 tháng, bị kẹp trong 3–12. |
| GET | `/api/v1/platform/saas-metrics/channels` | Danh sách cơ sở và kênh bán hiện tại. |
| POST | `/api/v1/platform/saas-metrics/channels/{businessId}` | Gán kênh: body `{"channel":"DIRECT\|ONLINE\|PARTNER","note":"..."}`. Ghi nhật ký thao tác `UPDATE / SALES_CHANNEL`. |

Tất cả endpoint trả `403 PLATFORM_ADMIN_REQUIRED` nếu JWT không phải platform admin.

## 4. Cách thử trên web

1. Đăng nhập bằng tài khoản có quyền `PLATFORM_ADMIN` (claim `platform_role`,
   `app_metadata.role`, allowlist trong `.env`, hoặc bảng `platform_admins`).
2. Vào menu **Doanh thu SaaS** (chỉ hiện với platform admin) → `/platform/saas-metrics`.
3. Đổi bộ lọc 3/6/12 tháng, bấm **Làm mới**.
4. Ở cuối trang, đổi dropdown kênh của một cơ sở sang **Online** hoặc **Đối tác**.
   Breakdown “Theo kênh bán” và bảng chi tiết phải đổi theo; có SnackBar xác nhận.
5. Kiểm tra DB:

```sql
select business_id, channel, note, updated_at
from public.platform_sales_channels
order by updated_at desc limit 10;

select month_start, plan_name, channel, mrr, new_businesses, churned_businesses, churn_rate, arpu
from public.saas_metrics_monthly
order by month_start desc limit 20;
```

## 5. Kiểm tra nhanh bằng curl (có token platform admin)

```bash
BASE=http://localhost:8080/api/v1
TOKEN="<access token của platform admin>"
curl -H "Authorization: Bearer $TOKEN" "$BASE/platform/saas-metrics?months=6"
curl -H "Authorization: Bearer $TOKEN" "$BASE/platform/saas-metrics/channels"
curl -X POST -H "Authorization: Bearer $TOKEN" -H 'Content-Type: application/json' \
  -d '{"channel":"ONLINE","note":"Thử D6-11"}' \
  "$BASE/platform/saas-metrics/channels/<business-uuid>"
```

## 6. Test đã chạy

- Backend `SaasMetricsServiceTest`: 6/6 (quy đổi năm/tháng, bỏ PENDING, tách gói/kênh, churn, gán kênh + audit, từ chối kênh sai).
- Flutter `e36_2_saas_metrics_test.dart`: 3/3 (hiện chỉ số, đổi kênh gọi API, banner lỗi).
- `flutter analyze` các file đổi: 0 issue.
- Parse SQL bằng `pglast`: 10 statement OK.
