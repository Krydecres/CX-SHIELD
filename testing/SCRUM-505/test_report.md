# Test Report — SCRUM-505: [E32.3] Kiểm thử chức năng phiên đăng nhập và thiết bị (D6-03)

## 1. Thông tin chung
- **Jira Task**: [SCRUM-505](https://nhom3qnu.atlassian.net/browse/SCRUM-505) (Story cha: [SCRUM-468](https://nhom3qnu.atlassian.net/browse/SCRUM-468))
- **Loại kiểm thử**: Kiểm thử chức năng thủ công trên ứng dụng chạy thật (`qa-bb`)
- **Người thực hiện**: Dong Gun Lê Ngô
- **Thời gian**: 12/12/2026 13:39–13:43 (GMT+7)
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
- Màn `Phiên & thiết bị (D6-03)` tại `/#/settings/security` hiển thị đầy đủ danh sách thiết bị đang đăng nhập, địa chỉ IP, phương thức đăng nhập, thời gian hoạt động gần nhất và lịch sử đăng nhập 7 ngày.
- Thao tác bấm `Thu hồi` trên phiên `845b44ff-f23e-4a75-9d6f-e76d9ba0bde4` gọi `DELETE /api/v1/security/sessions/{id}` (`204 No Content`), cập nhật ngay danh sách từ 7 xuống 6 và ghi chính xác `revoked_at` trong bảng `public.login_sessions`.

## 4. Danh mục bằng chứng (`testing/SCRUM-505/evidence/`)
- `tc01_security_initial.png` — Trang Bảo mật & cài đặt tài khoản `/#/settings/security`.
- `tc02_sessions_list.png` — Tab `Phiên & thiết bị (D6-03)` hiển thị 7 phiên hoạt động.
- `tc03_session_revoked.png` — Sau khi thu hồi 1 phiên từ xa (banner thành công, còn 6 phiên).
- `db_supabase_login_sessions_505.png` — Đối chiếu trực tiếp bảng `public.login_sessions` trên Supabase Postgres thật.

## 5. Kết luận
- **ĐẠT (PASS 4/4)** — Chuyển trạng thái Jira `SCRUM-505` sang **`In Review`**.
