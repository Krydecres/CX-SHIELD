# Báo cáo Kết quả Kiểm thử — SCRUM-528 ([E35.2] qa-wb)

- **Story cha**: SCRUM-476 (E35.2)
- **Task code**: SCRUM-492
- **Người kiểm thử**: Dong Gun Lê Ngô
- **Ngày kiểm thử**: 2026-12-15
- **Môi trường**: Nhánh `dev` (`747746c`), Backend Spring Boot (`localhost:8080`), Flutter Web (`localhost:3000`), Supabase Postgres thật

## Tổng hợp Kết quả

| Hạng mục | Số lượng |
|---|---|
| Tổng số Test Case | **5** |
| Pass | **4** |
| Fail | **1** |
| Bug phát hiện | **1** (SCRUM-616) |

## Tóm tắt thực hiện

Kiểm thử hộp trắng `PushNotificationService` (hộp thư, đếm chưa đọc, đánh dấu đã đọc, xóa, phân quyền). Phát hiện 1 bug Medium (`SCRUM-616` — cross-tenant IDOR trên broadcast `markRead()`).

## Test Script

- File: `backend/src/test/java/com/cxshield/backend/push/Scrum528PushNotifWbTest.java`
- Lệnh chạy: `mvnw.cmd -B test -Dtest=Scrum528PushNotifWbTest`
- Kết quả chạy tự động: **PASS (0 errors, 0 failures)**

## Danh sách Bug đã tạo trên Jira

- [SCRUM-616](https://nhom3qnu.atlassian.net/browse/SCRUM-616)

## Kết luận

Hoàn thành kiểm thử và đã log bug (SCRUM-616); chuyển **In Review** chờ Dev khắc phục để retest.
