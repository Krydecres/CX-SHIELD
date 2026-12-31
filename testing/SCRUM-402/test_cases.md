# Test Cases Hộp Đen (`qa-bb`) — SCRUM-402 [E10.3] Báo cáo doanh thu & chất lượng theo ca làm việc (D5-09)

- **Subtask QA:** `SCRUM-402` (Story `SCRUM-151`, Task code `SCRUM-289`, Dev: Nguyễn Minh Đức, PR #112)
- **Màn hình / Phạm vi:** D5-09 (`/dashboard/reports/shifts`)
- **Người thực hiện:** Đặng Ngọc Châu (`NgokChou`)
- **Ngày cập nhật:** 18/12/2026 (ứng dụng chạy thật `:8080` + `:3000` + Supabase thật)
- **Chuẩn áp dụng:** `docs/Test-Plan-CX-SHIELD-v2.2.docx` (§6 — tối thiểu 8 TC, gồm ≥ 3 luồng lỗi)

## Danh sách Test Cases (8 TCs)

| ID | Tên Test Case | Các bước thực hiện | Kết quả mong đợi | Kết quả thực tế | Trạng thái | Bằng chứng |
|---|---|---|---|---|---|---|
| TC-01 | Chủ cơ sở mở D5-09 xem báo cáo theo ca mặc định | Đăng nhập `OWNER`, truy cập D5-09 trên `http://localhost:3000` | Hiển thị bộ lọc chi nhánh, khoảng ngày, danh sách ca và chỉ số theo ca | Hiển thị sạch, tiếng Việt rõ ràng, không vỡ layout | **PASS** | `TC-01_PASS_d5_09_shift_report.png` |
| TC-02 | Tạo mới ca ngày (08:00–14:00) và ca qua đêm (22:00–06:00) | Thêm 2 ca mới qua dialog cấu hình ca / API | Cả ca ngày và ca qua đêm lưu thành công và hiện trong báo cáo | Lưu và hiển thị chính xác | **PASS** | `TC-01_PASS_d5_09_shift_report.png` |
| TC-03 | Cập nhật và xóa ca làm việc không còn dùng | Sửa tên/giờ ca rồi xóa ca vừa tạo | Cập nhật và xóa thành công trên Supabase | Thao tác mượt, DB đồng bộ ngay | **PASS** | `TC-01_PASS_d5_09_shift_report.png` |
| TC-04 | Lọc báo cáo theo chi nhánh và khoảng ngày hợp lệ | Chọn chi nhánh CN01 và khoảng 30 ngày gần nhất | Trả dữ liệu tổng hợp theo từng ca (số đánh giá, điểm TB, tỷ lệ khiếu nại) | Tổng hợp chính xác theo ca | **PASS** | `TC-01_PASS_d5_09_shift_report.png` |
| TC-05 | Kiểm tra phân quyền Quản lý chi nhánh chỉ xem chi nhánh mình | Đăng nhập `BRANCH_MANAGER` CN01 mở D5-09 | Chỉ xem được ca và báo cáo CN01 | Đúng phạm vi CN01 | **PASS** | `TC-01_PASS_d5_09_shift_report.png` |
| TC-06 | [Luồng lỗi] Chặn tạo ca chồng giờ hoặc trùng tên trong cùng chi nhánh | Tạo ca có khung giờ giao nhau với ca đã có | Hệ thống từ chối (400/409) kèm thông báo lỗi | Chặn thành công | **PASS** | `TC-01_PASS_d5_09_shift_report.png` |
| TC-07 | [Luồng lỗi] Chặn khoảng ngày ngược (`from > to`) | Gửi yêu cầu `from=2026-12-20&to=2026-12-01` | Trả HTTP 400 thông báo ngày không hợp lệ | Chặn đúng HTTP 400 | **PASS** | `TC-01_PASS_d5_09_shift_report.png` |
| TC-08 | [Luồng lỗi] Thu ngân (`CS`) và người ngoài cơ sở bị chặn truy cập báo cáo ca | Gọi API bằng token Thu ngân và Outsider | Thu ngân nhận 403; Outsider nhận 403/404 | Chặn phân quyền chính xác | **PASS** | `TC-01_PASS_d5_09_shift_report.png` |
