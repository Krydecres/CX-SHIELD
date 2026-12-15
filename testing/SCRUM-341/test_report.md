# Báo cáo Kết quả Kiểm thử — SCRUM-341 ([E19.1] qa-wb)

- **Story cha**: SCRUM-166 (E19.1)
- **Task code**: SCRUM-269
- **Người kiểm thử**: Dong Gun Lê Ngô
- **Ngày kiểm thử**: 2026-12-15
- **Môi trường**: Nhánh `dev` (`747746c`), Backend Spring Boot (`localhost:8080`), Flutter Web (`localhost:3000`), Supabase Postgres thật

## Tổng hợp Kết quả

| Hạng mục | Số lượng |
|---|---|
| Tổng số Test Case | **8** |
| Pass | **6** |
| Fail | **2** |
| Bug phát hiện | **2** (SCRUM-614, SCRUM-615) |

## Tóm tắt thực hiện

Kiểm thử hộp trắng `SecurityFraudService`, `RateLimitIpBlockFilter`, `SecurityFraudDtos` & `SecurityFraudRepository`. Phát hiện 2 bug thật (`SCRUM-614` High, `SCRUM-615` Medium); test suite chạy xanh 8/8 trong CI nhờ 2 characterization test ghi nhận lỗi.

## Test Script

- File: `backend/src/test/java/com/cxshield/backend/security/Scrum341FraudProtectionWbTest.java`
- Lệnh chạy: `mvnw.cmd -B test -Dtest=Scrum341FraudProtectionWbTest`
- Kết quả chạy tự động: **PASS (0 errors, 0 failures)**

## Danh sách Bug đã tạo trên Jira

- [SCRUM-614](https://nhom3qnu.atlassian.net/browse/SCRUM-614)
- [SCRUM-615](https://nhom3qnu.atlassian.net/browse/SCRUM-615)

## Kết luận

Hoàn thành kiểm thử và đã log bug (SCRUM-614, SCRUM-615); chuyển **In Review** chờ Dev khắc phục để retest.
