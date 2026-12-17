# Test Report — SCRUM-514: [E33.3] Kiểm thử chức năng gửi và theo dõi yêu cầu hỗ trợ (D6-06)

## 1. Thông tin chung
- **Jira Task**: [SCRUM-514](https://nhom3qnu.atlassian.net/browse/SCRUM-514) (Story cha: [SCRUM-471](https://nhom3qnu.atlassian.net/browse/SCRUM-471))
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
- Màn `Yêu cầu hỗ trợ (D6-06)` tại `/#/support/tickets` hoạt động đầy đủ: chặn gửi form rỗng, tạo ticket thật lưu vào `public.support_tickets` (`id=d0513d8a-e086-47a2-9db4-edef2062c7a1`), cập nhật ngay bộ đếm `Tổng ticket / Đang mở / Quá hạn SLA`, và hiển thị chi tiết ticket kèm thời hạn phản hồi cam kết (`Hạn phản hồi: 2026-12-13 13:40:20.619014`, +24h), ô trao đổi và nút `Đánh dấu xử lý xong`.

## 4. Danh mục bằng chứng (`testing/SCRUM-514/evidence/`)
- `tc01_tickets_loaded.png` — Màn D6-06 ban đầu (`Tổng ticket: 0`).
- `tc02_ticket_validation.png` — Chặn gửi form khi để trống tiêu đề/mô tả.
- `tc03_ticket_created.png` — Tạo ticket thành công (`Tổng ticket: 1`, `Đang mở: 1`).
- `tc04_ticket_detail_sla.png` — Chi tiết ticket hiển thị hạn SLA, cuộc trao đổi và nút xử lý xong.
- `db_supabase_support_tickets_514.png` — Đối chiếu trực tiếp bản ghi trong `public.support_tickets` trên Supabase Postgres thật.

## 5. Kết luận
- **ĐẠT (PASS 4/4)** — Chuyển trạng thái Jira `SCRUM-514` sang **`In Review`**.
