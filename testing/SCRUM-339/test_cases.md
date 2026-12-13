# Test Cases — SCRUM-339: [E12.2] Kiểm thử chức năng trả lời đánh giá Google theo mẫu

- **Story:** SCRUM-156 [E12.2] Phản hồi đánh giá lên Google Maps kèm thư viện mẫu — D4-07
- **Task code:** SCRUM-268 (Long Quốc Cường)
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
| TC-01 | Luồng chính | Mở hộp trả lời có gợi ý mẫu | Bấm Trả lời trên đánh giá 2★ | Có nội dung đánh giá và các mẫu | Có 3 mẫu chọn nhanh | **PASS** | evidence/TC-01_PASS_hop-tra-loi-co-mau.jpg | — |
| TC-02 | Luồng sai | Gửi trả lời rỗng | Bấm Gửi trả lời khi trống | Báo lỗi | "Vui lòng nhập nội dung trả lời." | **PASS** | evidence/TC-02_PASS_tra-loi-rong.jpg | — |
| TC-03 | Luồng chính | Chọn mẫu điền sẵn nội dung | Bấm mẫu "Xin lỗi…" | Điền nội dung mẫu | Điền đúng (lỗi cũ vẫn hiện — SCRUM-609) | **PASS** | evidence/TC-03_PASS_chon-mau.jpg | — |
| TC-04 | Luồng chính | Gửi trả lời | Bấm Gửi trả lời | Lưu, hiện ở Đã trả lời | "Đã trả lời · chờ đồng bộ lên Google" | **PASS** | evidence/TC-04_PASS_da-tra-loi-cho-dong-bo.jpg | — |
| TC-05 | Luồng sai | Thêm mẫu rỗng | Quản lý mẫu → Thêm mẫu khi trống | Báo lỗi | "Vui lòng nhập nội dung mẫu trả lời." | **PASS** | evidence/TC-05_PASS_mau-rong.jpg | — |
| TC-06 | Luồng chính | Thêm mẫu mới | Nhập nội dung → Thêm mẫu | Mẫu xuất hiện đầu danh sách | Đúng | **PASS** | evidence/TC-06_PASS_them-mau.jpg | — |
| TC-07 | Luồng sai | Xoá mẫu có xác nhận | Bấm thùng rác | Hỏi xác nhận trước khi xoá | Xoá ngay, không hỏi | **FAIL** | evidence/TC-07_FAIL_xoa-khong-xac-nhan.jpg | SCRUM-609 |
| TC-08 | Luồng chính | Câu trả lời xuất hiện trên Google Maps | Xem đánh giá trên Google | Câu trả lời đã đăng | Nhóm chưa có quyền Google Business Profile API | **BLOCKED** | — | — |
