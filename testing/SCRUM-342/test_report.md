# Báo cáo Kết quả Kiểm thử — SCRUM-342 ([E19.1] qa-bb)

- **Story cha**: SCRUM-166 (E19.1)
- **Task code**: SCRUM-269
- **Người kiểm thử**: Dong Gun Lê Ngô
- **Ngày kiểm thử**: 2026-12-15
- **Môi trường**: Nhánh `dev` (`747746c`), Backend Spring Boot (`localhost:8080`), Flutter Web (`localhost:3000`), Supabase Postgres thật

## Tổng hợp Kết quả

| Hạng mục | Số lượng |
|---|---|
| Tổng số Test Case | **5** |
| Pass | **3** |
| Fail | **2** |
| Bug phát hiện | **2** (SCRUM-614, SCRUM-615) |

## Tóm tắt thực hiện

Kiểm thử chức năng thực tế màn D3-14 (`localhost:3000/#/fraud`) + API live trên `localhost:8080` + Supabase thật. Xác nhận 2 lỗi thực tế `SCRUM-614` (High) và `SCRUM-615` (Medium).

## Bằng chứng Kiểm thử Thực tế & CSDL Supabase

- Ảnh màn hình live: `testing/SCRUM-342/evidence/tc01_d3_14_fraud_rate_limit_and_ip.png`
- Đối chiếu Supabase Postgres thật: `security_rate_limit_configs saved (public=30, feedback=15); blocked_ips verified & cleaned up after live test`

## Danh sách Bug đã tạo trên Jira

- [SCRUM-614](https://nhom3qnu.atlassian.net/browse/SCRUM-614)
- [SCRUM-615](https://nhom3qnu.atlassian.net/browse/SCRUM-615)

## Kết luận

Hoàn thành kiểm thử và đã log bug (SCRUM-614, SCRUM-615); chuyển **In Review** chờ Dev khắc phục để retest.
