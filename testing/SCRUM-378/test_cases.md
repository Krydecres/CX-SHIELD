# Test Cases — SCRUM-378: [E25.1] Kiểm thử chức năng link giới thiệu sau khảo sát (qa-bb)

- **Story cha:** SCRUM-181 (E25.1) | **Task code:** SCRUM-281
- **Người thực hiện:** Dong Gun Lê Ngô
- **Môi trường:** Backend http://localhost:8080 + Flutter Web http://localhost:3000 + Supabase thật (origin/dev@7668ddb)
- **Ngày chạy lại (gỡ Blocked sau fix SCRUM-576 & SCRUM-599):** 15/12/2026

| Mã TC | Tiền điều kiện | Các bước thực hiện | Dữ liệu nhập | Kết quả mong đợi | Kết quả thực tế | Trạng thái | Bằng chứng |
| :--- | :--- | :--- | :--- | :--- | :--- | :---: | :--- |
| TC-378-01 | Mở link khảo sát thật http://localhost:3000/s/MC-BAN846 | Đánh giá 5 sao để vào màn M1-02 | 5 sao | Hiển thị nút Giới thiệu bạn bè (M2-03) rõ ràng | Hiển thị đầy đủ nút Giới thiệu bạn bè (M2-03) | PASS | evidence/tc01_m1_02_referral_entry.png |
| TC-378-02 | Đang ở M1-02 sau khi hoàn thành khảo sát | Bấm nút Giới thiệu bạn bè (M2-03) | Session hoàn thành | POST /api/v1/surveys/{sessionId}/referral trả 200 OK (không còn 502 PGRST100), hiển thị đường dẫn ?ref=<CODE> và lưu thật trong public.referrals | Trả 200 OK, hiển thị http://localhost:3000/s/MC-BAN846?ref=7QBMX6ZC9X và lưu bản ghi id=9b9ca230-189a-4d4e-b372-0c0792657356 trên Supabase | PASS | evidence/tc02_m2_03_referral_generated.png, evidence/supabase_verify_2026-12-15.txt |
| TC-378-03 | Đang ở M2-03 đã có link giới thiệu | Bấm nút Sao chép link | Click Copy | Sao chép link vào clipboard và báo phản hồi thành công | Thực hiện thao tác sao chép thành công, không lỗi UI | PASS | evidence/tc03_m2_03_referral_copied.png |
| TC-378-04 | Đã có link giới thiệu thật | Mở đường dẫn http://localhost:3000/s/MC-BAN846?ref=7QBMX6ZC9X ở trình duyệt khách thứ 2 | URL chứa ?ref=7QBMX6ZC9X | Tải mượt màn khảo sát M1-01 với tham số ef, không lỗi | Tải thành công màn khảo sát M1-01 với URL giữ đúng ?ref=7QBMX6ZC9X | PASS | evidence/tc04_friend_opens_ref_link.png |
| TC-378-05 | Phiên khảo sát mới tạo chưa đánh giá sao (SCRUM-576) | Gọi POST /api/v1/surveys/{sessionId}/referral trước khi đánh giá | sessionId trạng thái chưa hoàn thành | Trả đúng HTTP 409 REFERRAL_PRECONDITION_FAILED, không trả 500 | Trả HTTP 409: {"code":"REFERRAL_PRECONDITION_FAILED","message":"Phiên khảo sát chưa hoàn thành"} | PASS | evidence/supabase_verify_2026-12-15.txt |