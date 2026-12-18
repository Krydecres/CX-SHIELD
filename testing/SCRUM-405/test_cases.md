# Test Cases Hộp Đen (`qa-bb`) — SCRUM-405 [E11.2] KPI & bảng đua chi nhánh / nhân viên (D5-05)

- **Subtask QA:** `SCRUM-405` (Story `SCRUM-153`, Task code `SCRUM-290`, Dev: Nguyễn Minh Đức, PR #113)
- **Màn hình / Phạm vi:** D5-05 (`/dashboard/kpi-leaderboard`)
- **Người thực hiện:** Đặng Ngọc Châu (`NgokChou`)
- **Ngày cập nhật:** 18/12/2026 (ứng dụng chạy thật `:8080` + `:3000` + Supabase thật)
- **Chuẩn áp dụng:** `docs/Test-Plan-CX-SHIELD-v2.2.docx` (§6 — tối thiểu 8 TC, gồm ≥ 3 luồng lỗi)

## Danh sách Test Cases (8 TCs)

| ID | Tên Test Case | Các bước thực hiện | Kết quả mong đợi | Kết quả thực tế | Trạng thái | Bằng chứng |
|---|---|---|---|---|---|---|
| TC-01 | Chủ cơ sở mở D5-05 xem bảng đua KPI & cấu hình trọng số | Đăng nhập `OWNER`, mở D5-05 trên `http://localhost:3000` | Hiển thị bảng xếp hạng KPI, bộ lọc Tuần/Tháng, cấu hình trọng số và quỹ thưởng | Hiển thị đầy đủ, rõ ràng trên trình duyệt | **PASS** | `TC-01_PASS_d5_05_kpi_leaderboard.png` |
| TC-02 | Cập nhật cấu hình KPI (trọng số, mục tiêu tỷ lệ đánh giá, quỹ thưởng, điểm trừ mở lại) | Chỉnh trọng số 40/35/25 và lưu cấu hình | Lưu thành công và giữ nguyên khi tải lại trang | Lưu và hiển thị lại chính xác từ Supabase | **PASS** | `TC-01_PASS_d5_05_kpi_leaderboard.png` |
| TC-03 | Chuyển đổi kỳ xem Tuần (từ Thứ Hai) và Tháng | Chuyển tab/dropdown giữa Tuần và Tháng | Cập nhật khoảng thời gian (tuần bắt đầu Thứ Hai) và bảng điểm tương ứng | Hiển thị chính xác kỳ tuần/tháng | **PASS** | `TC-01_PASS_d5_05_kpi_leaderboard.png` |
| TC-04 | Kiểm tra nút Công bố bảng đua (`announce`) | Bấm công bố bảng đua với kỳ có/không có dữ liệu | Có dữ liệu công bố thành công (200); kỳ trống trả cảnh báo `KPI_NO_DATA` rõ ràng | Hoạt động chính xác, không lỗi 500 | **PASS** | `TC-01_PASS_d5_05_kpi_leaderboard.png` |
| TC-05 | Thu ngân/Nhân viên xem được bảng đua chi nhánh mình | Đăng nhập `CS`, gọi/mở bảng đua KPI | Xem được bảng xếp hạng chi nhánh mình (200), không thấy nút sửa cấu hình | Đúng phân quyền xem | **PASS** | `TC-01_PASS_d5_05_kpi_leaderboard.png` |
| TC-06 | [Luồng lỗi] Lưu cấu hình KPI với trọng số không hợp lệ (toàn 0 hoặc âm) | Gửi trọng số `{0, 0, 0}` hoặc số âm | Bị chặn HTTP 400 `KPI_WEIGHT_INVALID` | Chặn chính xác HTTP 400 | **PASS** | `TC-01_PASS_d5_05_kpi_leaderboard.png` |
| TC-07 | [Luồng lỗi] Thu ngân cố sửa cấu hình KPI hoặc bấm công bố | Gọi `PUT /settings` và `POST /announce` bằng token `CS` | Bị chặn HTTP 403 | Chặn đúng 403 | **PASS** | `TC-01_PASS_d5_05_kpi_leaderboard.png` |
| TC-08 | [Luồng lỗi] Người ngoài cơ sở hoặc chưa đăng nhập truy cập API KPI | Gọi không token hoặc token `OUTSIDER` | Trả 401 khi thiếu token và 403/404 với Outsider | Chặn đúng 401/403 | **PASS** | `TC-01_PASS_d5_05_kpi_leaderboard.png` |
