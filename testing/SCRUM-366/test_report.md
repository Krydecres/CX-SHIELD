# Test Report — SCRUM-366: [E5.2] Kiểm thử chức năng mã QR theo bàn, khu vực, nhân viên, ca (D3-10)

## 1. Thông tin chung
- **Jira Task**: [SCRUM-366](https://nhom3qnu.atlassian.net/browse/SCRUM-366) (Story cha: [SCRUM-135](https://nhom3qnu.atlassian.net/browse/SCRUM-135))
- **Loại kiểm thử**: Kiểm thử chức năng thủ công trên ứng dụng chạy thật (`qa-bb`)
- **Người thực hiện**: Dong Gun Lê Ngô
- **Thời gian**: 12/12/2026 11:50–12:02 (GMT+7)
- **Môi trường**: Nhánh `dev` (`b913764`), Spring Boot `http://localhost:8080` + Flutter Web `http://localhost:3000` + Supabase Postgres thật (`rpfuwnwanlbovozkykee`)

## 2. Tổng hợp kết quả
| Chỉ số | Giá trị |
| :--- | :--- |
| Tổng số Test Case | **4** |
| Pass | **4** |
| Fail | **0** |
| Blocked | **0** |
| Tỷ lệ Pass | **100%** |
| Bug phát hiện | **0** |

## 3. Nhận xét & Đối chiếu dữ liệu thật
- Màn `Quản lý mã QR (D3-10)` hoạt động ổn định: kiểm tra validation bỏ trống tên đối tượng (`"Vui lòng nhập tên đối tượng"`), tạo thành công mã QR theo bàn (`Bàn QA 01`, tự sinh mã `MC-BAN712`), hỗ trợ tìm kiếm/lọc theo tên hoặc mã QR.
- Khi khách vãng lai mở link thật `http://localhost:3000/#/s/MC-BAN712`, hệ thống nhận diện đúng `tableOrAreaCode = "Bàn QA 01"` và ghi lượt quét vào `public.survey_sessions` liên kết đúng `qr_code_id = 94b82dbf-6088-4c79-a530-9e8490d1b468`.

## 4. Danh mục bằng chứng (`testing/SCRUM-366/evidence/`)
- `tc01_qr_management_loaded.png` — Màn D3-10 tải thành công với bộ lọc chi nhánh/loại/trạng thái.
- `tc02_qr_empty_validation.png` — Validation lỗi khi bỏ trống tên bàn.
- `tc03_qr_created_list.png` — Mã `Bàn QA 01 (MC-BAN712)` hiển thị trong danh sách sau khi tạo thành công.
- `tc04_qr_search_filter.png` — Tìm kiếm theo mã `MC-BAN712`.
- `db_supabase_qr_codes_366.png` — Đối chiếu trực tiếp bảng `public.qr_codes` và đếm `survey_sessions` trên Supabase Postgres thật.

## 5. Kết luận
- **ĐẠT (PASS 4/4)** — Chuyển trạng thái Jira `SCRUM-366` sang **`In Review`**.
