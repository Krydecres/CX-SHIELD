# Test Cases — SCRUM-375: [E9.2] Kiểm thử chức năng danh sách khách hàng phân nhóm (qa-bb)

- **Story cha:** SCRUM-147 (E9.2) | **Task code:** SCRUM-280
- **Người thực hiện:** Dong Gun Lê Ngô
- **Môi trường:** Backend http://localhost:8080 + Flutter Web http://localhost:3000 + Supabase thật (origin/dev@7668ddb)
- **Ngày chạy lại (gỡ Blocked sau fix SCRUM-578 & SCRUM-603):** 15/12/2026

| Mã TC | Tiền điều kiện | Các bước thực hiện | Dữ liệu nhập | Kết quả mong đợi | Kết quả thực tế | Trạng thái | Bằng chứng |
| :--- | :--- | :--- | :--- | :--- | :--- | :---: | :--- |
| TC-375-01 | Đăng nhập OWNER qa.donggun.s2b@cxshield.test | Mở mục Khách hàng phân nhóm (D4-09, #/customers/segments) | Tab mặc định Promoters | GET /api/v1/customer-segments trả 200 OK, không còn lỗi 502 UPSTREAM_ERROR; hiển thị giao diện/empty-state rõ ràng | Trả HTTP 200 OK, hiển thị sạch màn hình D4-09 với 2 tab Promoters/Detractors, ô tìm kiếm và empty-state đúng nghiệp vụ | PASS | evidence/tc01_d4_09_promoters_200.png |
| TC-375-02 | Đang ở màn D4-09 | Chuyển sang tab Detractors (Khách hàng có trải nghiệm xấu) | segment=DETRACTORS | GET /api/v1/customer-segments?segment=DETRACTORS trả 200 OK, không lỗi 502 | Trả HTTP 200 OK, không lỗi 502/crash | PASS | evidence/tc02_d4_09_detractors_200.png, evidence/supabase_verify_2026-12-15.txt |
| TC-375-03 | Giá trị biên phân trang lớn (SCRUM-578) | Gọi GET /api/v1/customer-segments?branchId=...&page=200000000&size=20 | page=200000000, size=20 | Trả 200 OK với items=[], không tràn số nguyên 500 | Trả HTTP 200 OK, {"items":[],"page":200000000,"size":20,"totalElements":0,"totalPages":0} | PASS | evidence/supabase_verify_2026-12-15.txt |
| TC-375-04 | Kiểm tra đối chiếu CSDL Supabase thật | Kiểm tra bảng public.customer_segments trên Supabase | Schema migration 
4_e9_2_customer_segments.sql | Bảng tồn tại đủ 14 cột (ranch_id, segment, last_interaction_at, customer_name, customer_phone...) | Xác minh trực tiếp qua JDBC có đủ 14/14 cột khớp với CustomerSegmentRepository | PASS | evidence/supabase_verify_2026-12-15.txt |
| TC-375-05 | Không đăng nhập (vai trò không có quyền) | Gọi GET /api/v1/customer-segments không kèm JWT | Không có Authorization header | Bị từ chối 401 Unauthorized | Trả đúng 401 Unauthorized | PASS | Log API 15/12/2026 |