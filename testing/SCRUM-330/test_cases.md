# Test Cases — SCRUM-330: [E18.1] Kiểm thử chức năng ngưỡng cảnh báo khủng hoảng

- **Story:** SCRUM-164 [E18.1] Thiết lập ngưỡng cảnh báo khủng hoảng — D4-06
- **Task code:** SCRUM-265 (Long Quốc Cường)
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
| TC-01 | Luồng chính | Mở màn ngưỡng | Menu Ngưỡng cảnh báo khủng hoảng | Hiện công tắc và 3 ô, mặc định 3/30/70 | Đúng | **PASS** | evidence/TC-01_PASS_mac-dinh.jpg | — |
| TC-02 | Luồng sai | Số phản hồi 1 sao = 0 | Nhập 0 → Lưu | Báo lỗi, không lưu | "Nhập số nguyên từ 1 đến 100." | **PASS** | evidence/TC-02_PASS_so-1-sao-bang-0.jpg | — |
| TC-03 | Luồng sai | Khoảng thời gian là chữ | Nhập "abc" → Lưu | Báo lỗi | "Nhập số nguyên từ 1 đến 1440." | **PASS** | evidence/TC-03_TC-04_PASS_abc-va-101.jpg | — |
| TC-04 | Luồng sai | Ngưỡng hài lòng 101% | Nhập 101 → Lưu | Báo lỗi | "Nhập tỷ lệ từ 0 đến 100%." | **PASS** | evidence/TC-03_TC-04_PASS_abc-va-101.jpg | — |
| TC-05 | Luồng sai | Sửa lại giá trị hợp lệ sau khi báo lỗi | Sửa 45 và 75 | Lỗi tự biến mất | Lỗi cũ vẫn hiện tới khi bấm Lưu | **FAIL** | evidence/TC-05_FAIL_loi-cu-khong-xoa.jpg | SCRUM-609 |
| TC-06 | Luồng chính | Lưu ngưỡng hợp lệ | 4 / 45 / 75 → Lưu | Thông báo đã lưu, CSDL đúng | "Đã lưu ngưỡng cảnh báo khủng hoảng."; alert_rules = 4/45/75 | **PASS** | evidence/TC-06_PASS_luu-4-45-75.jpg | — |
| TC-07 | Luồng chính | Tắt cảnh báo | Tắt công tắc → Lưu | is_enabled = false | Lưu thành công, CSDL is_enabled = false | **PASS** | evidence/TC-07_PASS_tat-canh-bao.jpg | — |
| TC-08 | Luồng chính | Tải lại giữ giá trị | Bấm Tải lại | Hiện đúng giá trị đã lưu | Công tắc tắt, giá trị giữ nguyên | **PASS** | evidence/TC-08_PASS_tai-lai-giu-gia-tri.jpg | — |
| TC-09 | Luồng chính | Nhận cảnh báo khi vượt ngưỡng | Tạo 3 phản hồi 1 sao trong 30 phút | Có cảnh báo qua kênh cảnh báo | Chưa có kênh nhận thử (Telegram/Zalo) cho chi nhánh | **BLOCKED** | — | — |
