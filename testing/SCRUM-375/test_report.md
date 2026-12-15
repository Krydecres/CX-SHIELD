# Test Report — SCRUM-375: [E9.2] Kiểm thử chức năng danh sách khách hàng phân nhóm (qa-bb)

- **Ngày thực hiện:** 15/12/2026 (kiểm thử lại trực tiếp sau khi Dev hợp nhất PR #64 sửa SCRUM-578 & áp dụng migration Supabase sửa SCRUM-603 trên dev@7668ddb)
- **Môi trường:** Backend http://localhost:8080 + Web http://localhost:3000 + Supabase Postgres thật
- **Tổng số Test Case:** 5
- **Pass:** 5 | **Fail:** 0 | **Blocked:** 0
- **Bug liên quan đã đóng Done:** SCRUM-578, SCRUM-603
- **Bug phát hiện mới:** 0

## Kết luận
Màn hình D4-09 (Khách hàng phân nhóm) đã tải ổn định 200 OK trên cả 2 tab Promoters/Detractors, không còn lỗi 502 UPSTREAM_ERROR và xử lý an toàn biên page lớn. Đủ điều kiện gỡ Blocked và chuyển SCRUM-375 sang **In Review**.