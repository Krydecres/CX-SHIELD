# Test Cases — SCRUM-513: [E33.3] Kiểm thử mã nguồn gửi và theo dõi yêu cầu hỗ trợ

- **Story cha:** SCRUM-471 (`[E33.3] Gửi Yêu cầu Hỗ trợ & Theo dõi Ticket có Cam kết Thời gian Phản hồi`)
- **Task code liên quan:** SCRUM-487 (Dev: Hiếu Vũ Đức)
- **Loại kiểm thử:** White-box (`qa-wb`)
- **Nhánh test:** `test/SCRUM-513-e33-3-support-tickets` (tạo từ `origin/dev@69b1d9a`)
- **Tester:** Dong Gun Lê Ngô
- **Ngày lập:** 10/12/2026

| Mã TC | Phạm vi / Hàm kiểm thử | Tiền điều kiện | Dữ liệu đầu vào | Kết quả mong đợi | Kết quả thực tế | Trạng thái | Bug |
|---|---|---|---|---|---|---|---|
| TC-WB-513-01 | `SupportTicketService.create`, `normalizeSeverity`, `normalizeType`, `slaFor` | `OWNER` thuộc cơ sở A | Tạo ticket đủ 4 mức `URGENT/HIGH/NORMAL/LOW`, giá trị rỗng mặc định, `title`/`description` trống, `severity`/`ticketType` lạ | SLA đúng `2h/8h/24h/72h`; mặc định `NORMAL`/`OTHER`; lỗi 400 `TITLE_REQUIRED`, `DESCRIPTION_REQUIRED`, `INVALID_SEVERITY`, `INVALID_TICKET_TYPE` | Khớp hoàn toàn | PASS | — |
| TC-WB-513-02 | Cách ly cơ sở (`businessId`) trên `list`, `getDetail`, `reply`, `changeStatus` | User A thuộc cơ sở A; ticket thuộc cơ sở B | User A gọi `list(B)`, `getDetail(A, ticketB)`, `reply(A, ticketB)` | Trả 404 (`BUSINESS_NOT_FOUND` / `TICKET_NOT_FOUND`), không rò rỉ hoặc sửa chéo cơ sở | Khớp hoàn toàn | PASS | — |
| TC-WB-513-03 | `SupportTicketService.changeStatus` & chặn `reply` sau khi đóng | User `STAFF` và `OWNER` thuộc cơ sở A; có 1 ticket `OPEN` | (1) `STAFF` gọi `changeStatus`; (2) `OWNER` gửi trạng thái lạ; (3) `OWNER` chuyển `RESOLVED` -> `CLOSED`; (4) gọi `reply` sau khi đóng | (1) 403 `FORBIDDEN`; (2) 400 `INVALID_STATUS`; (3) cập nhật `resolvedAt`/`closedAt`; (4) 400 `TICKET_CLOSED` | Khớp hoàn toàn | PASS | — |
| TC-WB-513-04 | `SupportTicketService.overdue` & `stats` | 1 ticket `URGENT` tạo trước 3 giờ (quá hạn SLA 2h), 1 ticket `LOW` chưa quá hạn, 1 ticket `URGENT` đã `RESOLVED` | Gọi `overdue()` và `stats()` | `overdue` chỉ trả đúng 1 ticket đang mở quá hạn SLA; `stats.total=3`, `open=2`, `overdue=1` | Khớp hoàn toàn | PASS | — |
| TC-WB-513-05 | `SupportTicketService.reply` validation nội dung rỗng | Có 1 ticket `OPEN` | Gọi `reply` với `content = "   "` | Ném 400 `CONTENT_REQUIRED` và không ghi bản ghi rỗng vào `support_ticket_messages` | Khớp hoàn toàn | PASS | — |
| TC-WB-513-06 | `SupportTicketService.reply` phân loại `senderType` & SLA `firstResponseAt` | Chủ cơ sở (`OWNER` — người tạo ticket) gửi thêm tin nhắn bổ sung trên ticket `OPEN` | Gọi `reply(token, ownerId, businessId, ticket.id, "Bổ sung ảnh lỗi")` | Tin nhắn của khách thuê bao phải có `senderType="CUSTOMER"`, KHÔNG tự ghi `firstResponseAt` và KHÔNG tính đã phản hồi SLA | Gán nhầm `senderType="STAFF"`, tự ghi `firstResponseAt=now` và đẩy `responseRate=100%` dù đội hỗ trợ nền tảng chưa phản hồi | FAIL | SCRUM-595 |
| TC-WB-513-07 | `SupportTicketService.create` validate `attachmentUrls` | `OWNER` thuộc cơ sở A | Truyền `attachmentUrls = ["javascript:alert(1)"]` | Phải từ chối bằng HTTP `400 Bad Request` (chỉ chấp nhận URL `http://` hoặc `https://`) | Lưu trực tiếp `"javascript:alert(1)"` vào `support_tickets.attachment_urls` không kiểm tra scheme | FAIL | SCRUM-596 |
| TC-WB-513-08 | Frontend `Ticket`, `TicketDetailData`, `TicketStatsData`, `TicketApi` & `flutter analyze` | `frontend/lib/features/e33_3_support_tickets` | Parse JSON đủ/thiếu trường, kiểm tra getter `overdue`, gọi `TicketApi` qua `MockClient` và chạy `flutter analyze` | Parse đúng, `overdue` false khi `RESOLVED`/`CLOSED`, `flutter analyze` 0 lỗi | Khớp hoàn toàn (`No issues found!`) | PASS | — |
