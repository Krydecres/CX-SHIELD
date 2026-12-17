# Test Report — SCRUM-378: [E25.1] Kiểm thử chức năng link giới thiệu sau khảo sát (qa-bb)

- **Ngày thực hiện:** 15/12/2026 (kiểm thử lại trực tiếp sau khi Dev hợp nhất PR #64 sửa SCRUM-576, SCRUM-599 trên dev@7668ddb)
- **Môi trường:** Backend http://localhost:8080 + Web http://localhost:3000 + Supabase Postgres thật
- **Tổng số Test Case:** 5
- **Pass:** 5 | **Fail:** 0 | **Blocked:** 0
- **Bug liên quan đã đóng Done:** SCRUM-575, SCRUM-576, SCRUM-599
- **Bug phát hiện mới:** 0

## Kết luận
Luồng tạo link giới thiệu sau khảo sát (M1-02 -> M2-03), lưu bản ghi thật trong bảng public.referrals (code=7QBMX6ZC9X), sao chép link, mở link ?ref= từ bạn bè và chặn tạo link khi chưa hoàn thành khảo sát (409) đều **PASS 5/5**. Đủ điều kiện gỡ Blocked và chuyển SCRUM-378 sang **In Review**.