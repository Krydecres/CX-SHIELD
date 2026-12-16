# Báo cáo Kết quả Kiểm thử — SCRUM-528 ([E35.2] qa-wb — Retest Done)

- **Story cha**: SCRUM-476 (E35.2) | **Task code**: SCRUM-492
- **Người kiểm thử**: Dong Gun Lê Ngô
- **Ngày retest**: 2026-12-16 | **Commit xác minh**: `dev@e4e0112`

## Tổng hợp Kết quả (Sau Retest)

| Hạng mục | Số lượng |
|---|---|
| Tổng số Test Case | **5** |
| Pass | **5** |
| Fail | **0** |
| Bug đã phát hiện & xác minh sửa xong | **1** ([SCRUM-616](https://nhom3qnu.atlassian.net/browse/SCRUM-616) -> **Done**) |

## Bằng chứng Retest
- Maven Surefire (`Scrum528PushNotifWbTest`, `PushNotificationServiceTest`): **100% PASS (0 failures)**.
- Live API trên `localhost:8080` + Supabase thật: `POST /api/v1/push/notifications` gửi tới `userId` không thuộc cơ sở -> **HTTP 422 `RECIPIENT_NOT_IN_BUSINESS`**.
- Kết luận: Đạt tiêu chí hoàn thành (**Done**).
