# Test Cases — SCRUM-336: [E12.1] Kiểm thử chức năng hộp thư đánh giá Google

- **Story:** SCRUM-155 [E12.1] Hộp thư đánh giá Google Maps đồng bộ tập trung — D4-07
- **Task code:** SCRUM-267 (Long Quốc Cường)
- **Loại kiểm thử:** Kiểm thử chức năng (qa-bb, hộp đen, thủ công)
- **Phiên bản kiểm thử:** `dev` @ `fac0407`
- **Người thực hiện:** Phạm Hữu Đức
- **Ngày thực hiện:** 13/12/2026

## 1. Điều kiện chuẩn bị

1. Chạy backend và web theo mục 12 Test Plan 2.1.
2. Đăng nhập OWNER Krydecres Stores bằng Google.
3. Chi nhánh Krydecres Stores có 2 khiếu nại 1–3 sao (3★ và 2★).

## 2. Test case

| ID | Nhóm | Tên test case | Các bước | Kết quả mong đợi | Kết quả thực tế | Trạng thái | Bằng chứng | Bug ID |
| :-- | :-- | :-- | :-- | :-- | :-- | :-- | :-- | :-- |
| TC-01 | Luồng chính | Mở hộp thư khi chưa có đánh giá | Menu Đánh giá Google | Báo chưa có đánh giá | "Chưa có đánh giá nào khớp bộ lọc." | **PASS** | evidence/TC-01_PASS_hop-thu-trong.jpg | — |
| TC-02 | Luồng chính | Có bộ lọc Tất cả / Chờ trả lời / Đã trả lời | Xem thanh lọc | Có 3 bộ lọc | Có | **PASS** | evidence/TC-01_PASS_hop-thu-trong.jpg | — |
| TC-03 | Luồng chính | Thẻ đánh giá có số sao, tên, nội dung, thời gian, trạng thái | Xem danh sách | Đủ thông tin | Đủ (trên dữ liệu đồng bộ) | **PASS** | evidence/TC-04_FAIL_b_danh-gia-mau-nhu-that.jpg | — |
| TC-04 | Luồng sai | Đồng bộ khi chưa kết nối Google Business Profile | Bấm Đồng bộ đánh giá | Báo chưa kết nối, không tạo dữ liệu giả | Nhập 5 đánh giá mẫu (LOCAL_SAMPLE) hiện như đánh giá thật | **FAIL** | evidence/TC-04_FAIL_a_dong-bo-local-sample.jpg | SCRUM-605 |
| TC-05 | Luồng chính | Lọc Đã trả lời | Bấm Đã trả lời | Chỉ đánh giá đã trả lời | Chỉ còn đánh giá vừa trả lời | **PASS** | evidence/TC-05_PASS_loc-da-tra-loi.jpg | — |
| TC-06 | Luồng sai | Nút Đồng bộ bị khoá khi đang đồng bộ | Bấm Đồng bộ, quan sát | Không bấm lặp được | Nút mờ, "Làm mới" mờ trong lúc tải | **PASS** | evidence/TC-04_FAIL_a_dong-bo-local-sample.jpg | — |
| TC-07 | Luồng chính | Đồng bộ đánh giá thật từ Google | Cấu hình GBP rồi đồng bộ | Lấy đánh giá thật | Nhóm chưa có quyền Google Business Profile API | **BLOCKED** | — | — |
| TC-08 | Luồng sai | Tài khoản không thuộc cơ sở không xem được | Đăng nhập tài khoản khác | 404 / không thấy | Không có tài khoản thử thứ hai (đã có ca API 404 trong script nhóm B) | **BLOCKED** | — | — |
