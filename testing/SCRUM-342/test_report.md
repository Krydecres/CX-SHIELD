# Báo cáo Kết quả Kiểm thử — SCRUM-342 ([E19.1] qa-bb — Retest Done)

- **Story cha**: SCRUM-166 (E19.1) | **Task code**: SCRUM-269
- **Người kiểm thử**: Dong Gun Lê Ngô
- **Ngày retest**: 2026-12-16 | **Commit xác minh**: `dev@e4e0112`

## Tổng hợp Kết quả (Sau Retest)

| Hạng mục | Số lượng |
|---|---|
| Tổng số Test Case | **5** |
| Pass | **5** |
| Fail | **0** |
| Bug đã xác minh sửa xong | **2** ([SCRUM-614](https://nhom3qnu.atlassian.net/browse/SCRUM-614), [SCRUM-615](https://nhom3qnu.atlassian.net/browse/SCRUM-615) -> **Done**) |

## Bằng chứng Retest Live trên `localhost:8080` + Supabase thật
- Ảnh giao diện D3-14: `testing/SCRUM-342/evidence/tc01_d3_14_fraud_rate_limit_and_ip.png`
- Live retest `SCRUM-615`: `POST /blocked-ips` với `"not-an-ip-abc"` -> `HTTP 400 VALIDATION_ERROR` (`ipAddress: Địa chỉ IP không đúng định dạng IPv4 hoặc IPv6.`)
- Live retest `SCRUM-614`: Chặn `127.0.0.1` / `::1` -> `GET /api/v1/surveys/qr/MC-BAN846` trả `HTTP 403 IP_BLOCKED`, `POST /api/v1/feedbacks` trả `HTTP 403 IP_BLOCKED`; sau khi mở chặn trả `HTTP 200 OK`.
- Kết luận: Đạt tiêu chí hoàn thành (**Done**).
