# Test Cases — SCRUM-515: [E33.3] Kiểm thử tự động gửi và theo dõi yêu cầu hỗ trợ

- **Story cha:** SCRUM-471 (`[E33.3] Gửi Yêu cầu Hỗ trợ & Theo dõi Ticket có Cam kết Thời gian Phản hồi`)
- **Task code liên quan:** SCRUM-487 (Dev: Hiếu Vũ Đức)
- **Loại kiểm thử:** Automation & Regression (`qa-auto`)
- **Nhánh test:** `test/SCRUM-515-e33-3-support-tickets-auto` (tạo từ `origin/dev@69b1d9a`)
- **Tester:** Dong Gun Lê Ngô
- **Ngày lập:** 10/12/2026

| Mã TC | Lớp kiểm thử | Kịch bản tự động | Kết quả mong đợi | Kết quả thực tế | Trạng thái |
|---|---|---|---|---|---|
| TC-AUTO-515-01 | Backend MockMvc (`SupportTicketController`) | `POST /api/v1/support-tickets` tạo ticket `URGENT` kèm ảnh đính kèm -> `GET /api/v1/support-tickets` lọc theo `status=OPEN` -> `GET /api/v1/support-tickets/{id}` | HTTP `200`, SLA `slaDueAt = createdAt + 2h`, lưu đủ `attachmentUrls`, trả `detail.ticket` và `detail.messages` | Khớp hoàn toàn | PASS |
| TC-AUTO-515-02 | Backend MockMvc (`SupportTicketController`) | `POST /api/v1/support-tickets/{id}/reply` -> `POST /api/v1/support-tickets/{id}/status` (`RESOLVED`, `CLOSED`) -> thử `reply` lại sau khi đóng | `reply` ghi tin nhắn mới; `status` cập nhật `resolvedAt`/`closedAt`; `reply` trên ticket đóng trả `400 TICKET_CLOSED` | Khớp hoàn toàn | PASS |
| TC-AUTO-515-03 | Backend MockMvc (`SupportTicketController`) | `GET /api/v1/support-tickets/overdue` & `GET /api/v1/support-tickets/stats` + kiểm tra phân quyền `403` cho `STAFF` khi đổi trạng thái | `overdue` & `stats` trả số liệu chính xác; `STAFF` gọi `POST .../status` nhận HTTP `403 FORBIDDEN` | Khớp hoàn toàn | PASS |
| TC-AUTO-515-04 | Frontend API Flow (`TicketApi`) | Luồng đầy đủ: `create` -> `list` -> `detail` -> `reply` -> `setStatus` -> `stats` -> xử lý lỗi HTTP 404 | Payload/query chuẩn, parse đủ `Ticket`, `TicketDetailData`, `TicketStatsData`, ném `ApiException` khi 404 | Khớp hoàn toàn | PASS |
| TC-AUTO-515-05 | Full Regression Suite (Backend + Frontend) | Chạy toàn bộ bộ test hồi quy `mvnw test` (BE) và `flutter test` (FE) trên nhánh `test/SCRUM-515-e33-3-support-tickets-auto` | 100% test hồi quy BE và FE PASS, không phá vỡ chức năng hiện hữu | BE 749/749 PASS (`BUILD SUCCESS`), FE 400/400 PASS (`All tests passed!`) | PASS |
