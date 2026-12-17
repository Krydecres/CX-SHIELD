# Test Cases — SCRUM-318: [E2.3] Kiểm thử chức năng danh sách khiếu nại nội bộ

- **Story:** SCRUM-128 [E2.3] Danh sách khiếu nại nội bộ (1–3 sao) & trạng thái xử lý — D4-04
- **Task code:** SCRUM-261 (Long Quốc Cường)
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
| TC-01 | Luồng chính | Mở danh sách khiếu nại | Menu Khiếu nại nội bộ | Hiện bàn, ngày giờ, SĐT, nội dung, trạng thái | 2 khiếu nại: Bàn 01, ngày giờ, SĐT (nếu có), trạng thái Mới, nội dung | **PASS** | evidence/TC-01_PASS_danh-sach.jpg | — |
| TC-02 | Luồng chính | Danh sách cho thấy số sao | Nhìn ô đầu mỗi dòng | Thấy 3★ / 2★ | Ô tròn trống, không thấy số sao, không báo quá hạn | **FAIL** | evidence/TC-02_FAIL_khong-thay-so-sao.png | SCRUM-608 |
| TC-03 | Luồng chính | Mở chi tiết khiếu nại | Bấm một khiếu nại | Hiện số sao, vị trí, SĐT, nội dung, cảnh báo quá SLA | Đủ thông tin, có "Quá SLA · hạn xử lý 28/11/2026" | **PASS** | evidence/TC-03_PASS_chi-tiet.jpg | — |
| TC-04 | Luồng chính | Khiếu nại không có SĐT | Xem chi tiết khiếu nại 3★ | Ghi rõ chưa có SĐT | "Số điện thoại: Chưa cung cấp" | **PASS** | evidence/TC-03_PASS_chi-tiet.jpg | — |
| TC-05 | Luồng chính | Định dạng thời gian và trạng thái STT | Xem chi tiết | dd/MM/yyyy HH:mm, nhãn tiếng Việt | "2026-11-27 09:11:40.228007", "PENDING" | **FAIL** | evidence/TC-03_PASS_chi-tiet.jpg | SCRUM-608 |
| TC-06 | Luồng sai | Mở khiếu nại không tồn tại bằng đường dẫn | /#/complaints/00000000-…-0003 | Báo không tìm thấy, không vỡ trang | "Không tìm thấy khiếu nại hoặc bạn không có quyền truy cập." (API 404) | **PASS** | evidence/TC-06_PASS_khieu-nai-khong-ton-tai.jpg | — |
| TC-07 | Luồng sai | Nút Quay lại danh sách khi mở bằng đường dẫn | Ở TC-06 bấm "Quay lại danh sách" | Về /#/complaints | Không có tác dụng (Navigator.maybePop không có trang trước) | **FAIL** | evidence/TC-07_FAIL_quay-lai-khong-chay.jpg | SCRUM-608 |
| TC-08 | Luồng sai | Nhân viên STAFF chỉ xem chi nhánh được giao | Đăng nhập STAFF | Chỉ thấy khiếu nại chi nhánh mình | Không có tài khoản STAFF thử (cơ sở chỉ có OWNER) | **BLOCKED** | — | — |
