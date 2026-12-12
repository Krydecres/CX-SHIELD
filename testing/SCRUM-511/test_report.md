# Test Report — SCRUM-511: [E33.2] Kiểm thử chức năng checklist thiết lập ban đầu (D6-05)

## 1. Thông tin chung
- **Jira Task**: [SCRUM-511](https://nhom3qnu.atlassian.net/browse/SCRUM-511) (Story cha: [SCRUM-470](https://nhom3qnu.atlassian.net/browse/SCRUM-470))
- **Loại kiểm thử**: Kiểm thử chức năng thủ công trên ứng dụng chạy thật (`qa-bb`)
- **Người thực hiện**: Dong Gun Lê Ngô
- **Thời gian**: 12/12/2026 13:40–13:43 (GMT+7)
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
- Màn `Thiết lập ban đầu (D6-05)` tại `/#/setup/checklist` tự động khởi tạo 9 bước onboarding cho cơ sở mới, hiển thị rõ nút bấm mục tiêu từng màn hình, hỗ trợ đánh dấu `Xong` (cập nhật tiến độ `0/9 -> 1/9 (11%)` và lưu thật xuống `public.onboarding_checklist_items`) và nút `Mở màn hình` điều hướng chính xác sang `/#/qr-management`.

## 4. Danh mục bằng chứng (`testing/SCRUM-511/evidence/`)
- `tc02_checklist_step_action.png` — Màn D6-05 hiển thị đủ 9 bước (`0/9`, `0%`).
- `tc03_checklist_completed_step.png` — Sau khi đánh dấu `Xong` bước 1 (`Tiến độ: 1/9`, `11%`).
- `tc04_checklist_navigate_target.png` — Bấm `Mở màn hình` điều hướng đúng tới `/#/qr-management`.
- `db_supabase_checklist_511.png` — Đối chiếu trực tiếp 9 bản ghi trong `public.onboarding_checklist_items` trên Supabase Postgres thật.

## 5. Kết luận
- **ĐẠT (PASS 4/4)** — Chuyển trạng thái Jira `SCRUM-511` sang **`In Review`**.
