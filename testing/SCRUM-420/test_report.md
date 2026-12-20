# Báo Cáo Kiểm Thử Hộp Đen (`qa-bb`) — SCRUM-420 [E25.3] Thống kê hiệu quả giới thiệu & bảng xếp hạng đại sứ (D5-07)

## 1. Thông tin chung
- **Subtask QA:** `SCRUM-420` | **Story:** `SCRUM-182` | **Task code:** `SCRUM-295` (Dong Gun Lê Ngô, PR #101 (bổ sung #119))
- **Màn hình kiểm thử:** D5-07 (`/dashboard/referrals/analytics`) trên trình duyệt thật (`http://localhost:3000`) kết nối Backend (`http://localhost:8080`) và Supabase thật
- **Người kiểm thử:** Đặng Ngọc Châu (`NgokChou`) | **Ngày:** 20/12/2026 (retest PASS sau PR #133 @ `dev@ccbd1e6`)

## 2. Tổng hợp kết quả
| Tổng test case | PASS | FAIL | BLOCKED | Trạng thái đề xuất |
|---:|---:|---:|---:|---|
| **8** | **8** | **0** | **0** | Done (đã retest PASS SCRUM-635) |

## 3. Chi tiết kết quả & ảnh chụp bằng chứng
| ID | Tên Test Case | Trạng thái | Bằng chứng |
|---|---|---|---|
| TC-01 | Chủ cơ sở mở D5-07 xem tổng quan 4 chỉ số KPI và bảng xếp hạng đại sứ | **PASS** | `testing/SCRUM-420/evidence/TC-01_PASS_d5_07_referral_analytics.png` |
| TC-02 | Chuyển đổi khoảng thời gian 7 / 30 / 90 / 365 ngày trên UI | **PASS** | `testing/SCRUM-420/evidence/TC-01_PASS_d5_07_referral_analytics.png` |
| TC-03 | Chủ cơ sở lọc theo từng chi nhánh (CN01 / CN02) | **PASS** | `testing/SCRUM-420/evidence/TC-01_PASS_supabase_db.txt` |
| TC-04 | Đối chiếu trực tiếp số liệu hiển thị với bảng `referrals` và `referral_clicks` trên Supabase | **PASS** | `testing/SCRUM-420/evidence/TC-01_PASS_supabase_db.txt` |
| TC-05 | [Luồng lỗi — Bảo mật] Quản lý chi nhánh xem thống kê khi bỏ trống `branchId` | **PASS** | `testing/SCRUM-420/evidence/TC-05_PASS_retest_d5_07_bm_isolated.png, TC-01_PASS_supabase_db.txt` |
| TC-06 | [Luồng lỗi] Quản lý chi nhánh cố truyền `branchId` của chi nhánh khác (CN02) | **PASS** | `testing/SCRUM-420/evidence/TC-01_PASS_supabase_db.txt` |
| TC-07 | [Luồng lỗi] Tham số `days` ngoài biên (`days=0`, `days=366`) | **PASS** | `testing/SCRUM-420/evidence/TC-01_PASS_supabase_db.txt` |
| TC-08 | [Luồng lỗi] Người ngoài cơ sở (Outsider) hoặc chưa đăng nhập truy cập API | **PASS** | `testing/SCRUM-420/evidence/TC-01_PASS_supabase_db.txt` |

## 4. Lỗi phát hiện & Dọn dữ liệu kiểm thử
- **SCRUM-635 (High — Bảo mật/Phân quyền — ĐÃ SỬA & RETEST ĐẠT → Done):** Quản lý chi nhánh CN01 mở D5-07 (`/#/reports/referrals`) và gọi API không truyền `branchId` chỉ thấy đúng dữ liệu CN01 (`QA1912CN1`), không còn lộ dữ liệu hay SĐT khách của CN02.
- Toàn bộ cơ sở kinh doanh thử nghiệm (`QA Sprint3 Retest 1912`), chi nhánh, bản ghi con và 4 tài khoản QA (`qa.cx.*.s3.1912@example.test`) đã được xóa sạch khỏi Supabase sau khi kiểm thử.
