# Test Report — SCRUM-363: [E4.2] Kiểm thử chức năng tùy biến thương hiệu trang khảo sát (D3-06)

## 1. Thông tin chung
- **Jira Task**: [SCRUM-363](https://nhom3qnu.atlassian.net/browse/SCRUM-363) (Story cha: [SCRUM-132](https://nhom3qnu.atlassian.net/browse/SCRUM-132))
- **Loại kiểm thử**: Kiểm thử chức năng thủ công trên ứng dụng chạy thật (`qa-bb`)
- **Người thực hiện**: Dong Gun Lê Ngô
- **Thời gian**: 12/12/2026 11:50–12:02 (GMT+7)
- **Môi trường**: Nhánh `dev` (`b913764`), Spring Boot `http://localhost:8080` + Flutter Web `http://localhost:3000` + Supabase Postgres thật (`rpfuwnwanlbovozkykee`)

## 2. Tổng hợp kết quả
| Chỉ số | Giá trị |
| :--- | :--- |
| Tổng số Test Case | **5** |
| Pass | **5** |
| Fail | **0** |
| Blocked | **0** |
| Tỷ lệ Pass | **100%** |
| Bug phát hiện | **0** |

## 3. Nhận xét & Đối chiếu dữ liệu thật
- Toàn bộ chức năng tùy biến màu thương hiệu (`#RRGGBB`), kiểm tra sai định dạng (`#ZZZZZZ`), sửa thông điệp cảm ơn (giới hạn 500 ký tự) lưu xuống bảng `public.businesses` và `public.brand_settings` chính xác.
- Khi mở link khảo sát thật `http://localhost:3000/#/s/MC-BAN712`, giao diện khách hàng áp dụng ngay màu cam `#EA580C` và trả đúng thông điệp cảm ơn đã cấu hình.
- *Ghi chú UX nhỏ (không chặn)*: thông báo lỗi validation dưới ô hex màu (`Mã màu phải có d...`) hơi bị cắt ngang trên độ rộng ô nhập hiện tại — có thể tăng `errorMaxLines: 2` nếu cải thiện UX sau.

## 4. Danh mục bằng chứng (`testing/SCRUM-363/evidence/`)
- `tc01_brand_settings_loaded.png` — Màn D3-06 ban đầu.
- `tc02_brand_settings_saved.png` — Lưu thông điệp cảm ơn thành công (`45/500`).
- `tc04_brand_invalid_color.png` — Chặn lưu khi nhập mã màu sai `#ZZZZZZ`.
- `tc05_brand_color_updated.png` — Cập nhật màu `#EA580C` thành công.
- `tc03_guest_survey_brand_applied.png` — Trang khảo sát thật `/#/s/MC-BAN712` đổi sang màu `#EA580C`.
- `db_supabase_brand_settings_363.png` — Đối chiếu `public.businesses` + `public.brand_settings` trên Supabase Postgres thật.

## 5. Kết luận
- **ĐẠT (PASS 5/5)** — Chuyển trạng thái Jira `SCRUM-363` sang **`In Review`**.
