# Test Report — SCRUM-324: [E20.2] Kiểm thử chức năng chuyển giọng nói thành chữ (qa-bb)

- **Ngày thực hiện:** 15/12/2026 (kiểm thử lại trực tiếp sau khi Dev sửa xong SCRUM-598, SCRUM-601, SCRUM-604 trên dev@7668ddb)
- **Môi trường:** Backend http://localhost:8080 + Web http://localhost:3000 + Supabase Postgres thật
- **Tổng số Test Case:** 6
- **Pass:** 6 | **Fail:** 0 | **Blocked:** 0
- **Bug liên quan đã đóng Done:** SCRUM-598, SCRUM-601, SCRUM-604
- **Bug phát hiện mới:** 0

## Kết luận
Toàn bộ luồng chuyển giọng nói thành chữ (Web Speech API tiếng Việt trên M1-04), gửi góp ý thật (không còn lỗi 500 reCAPTCHA), lưu trữ 	ranscript_text + stt_status=COMPLETED trong public.feedbacks trên Supabase thật và hiển thị lại trên màn quản trị D4-04 đã **PASS 6/6**. Đủ điều kiện gỡ Blocked và chuyển SCRUM-324 sang **In Review**.