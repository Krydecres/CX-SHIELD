# Test Cases — SCRUM-333: [E18.2] Kiểm thử chức năng quy trình xử lý sự cố và phân công

- **Story:** SCRUM-165 [E18.2] Quy trình xử lý sự cố đa tầng, phân công & nhật ký — D4-05
- **Task code:** SCRUM-266 (Long Quốc Cường)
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
| TC-01 | Luồng sai | Đóng khiếu nại không ghi chú | Trạng thái Đóng kèm ghi chú, ghi chú trống → Lưu xử lý | Báo lỗi | "Vui lòng nhập ghi chú trước khi đóng khiếu nại." | **PASS** | evidence/TC-01_PASS_dong-khong-ghi-chu.jpg | — |
| TC-02 | Luồng sai | Voucher sai định dạng | Nhập "VOUCHER10" → Lưu | Báo lỗi | "ID voucher phải là UUID hợp lệ." | **PASS** | evidence/TC-02_PASS_voucher-sai.jpg | — |
| TC-03 | Luồng chính | Chuyển Đang xử lý kèm ghi chú | Đang xử lý + ghi chú → Lưu | Lưu, SLA đổi 72h | "Đã cập nhật tiến độ xử lý.", hạn 30/11/2026 | **PASS** | evidence/TC-03_PASS_luu-dang-xu-ly.jpg | — |
| TC-04 | Luồng chính | Phân công người phụ trách | Mở ô Người phụ trách | Có OWNER / nhân sự chi nhánh | Chỉ "Chưa phân công" | **FAIL** | evidence/TC-04_FAIL_khong-co-nguoi-phu-trach.jpg | SCRUM-607 |
| TC-05 | Luồng chính | Leo thang | Bấm Leo thang xử lý | Ưu tiên tăng 1 mức, có nhật ký | Bình thường → Cao, "Đã leo thang xử lý. Mức ưu tiên mới: Cao." | **PASS** | evidence/TC-05_PASS_leo-thang.jpg | — |
| TC-06 | Luồng chính | Quản lý duyệt phương án xin lỗi/bồi thường | Tìm thao tác duyệt | Có bước duyệt trước khi đóng | Không có | **FAIL** | evidence/TC-03_PASS_luu-dang-xu-ly.jpg | SCRUM-606 |
| TC-07 | Luồng chính | Nhật ký tiến độ | Xem khối Nhật ký | Tiếng Việt, tên người, nội dung bước | Chuỗi tiếng Anh, UUID | **FAIL** | evidence/TC-07_FAIL_nhat-ky-tieng-anh-uuid.png | SCRUM-608 |
| TC-08 | Luồng sai | Nhân viên nhận thông báo khi được phân công | Phân công cho STAFF | Có thông báo COMPLAINT_ASSIGNED | Không phân công được (SCRUM-607), không có STAFF thử | **BLOCKED** | — | — |
