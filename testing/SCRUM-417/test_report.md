# Báo Cáo Kiểm Thử Hộp Đen (`qa-bb`) — SCRUM-417 [E25.2] Trang đích giới thiệu & nhận voucher khách mới (M2-04)

## 1. Thông tin chung
- **Subtask QA:** `SCRUM-417` | **Story:** `SCRUM-181` | **Task code:** `SCRUM-294` (Dong Gun Lê Ngô, PR #100 (bổ sung #119))
- **Màn hình kiểm thử:** M2-04 (`/r/:code`) trên trình duyệt thật (`http://localhost:3000`) kết nối Backend (`http://localhost:8080`) và Supabase thật
- **Người kiểm thử:** Đặng Ngọc Châu (`NgokChou`) | **Ngày:** 20/12/2026 (retest PASS sau PR #133 @ `dev@ccbd1e6`)

## 2. Tổng hợp kết quả
| Tổng test case | PASS | FAIL | BLOCKED | Trạng thái đề xuất |
|---:|---:|---:|---:|---|
| **8** | **8** | **0** | **0** | Done (đã retest PASS SCRUM-636) |

## 3. Chi tiết kết quả & ảnh chụp bằng chứng
| ID | Tên Test Case | Trạng thái | Bằng chứng |
|---|---|---|---|
| TC-01 | Mở link giới thiệu công khai `/r/QA252CN01` trên trình duyệt không cần đăng nhập | **PASS** | `testing/SCRUM-417/evidence/TC-01_PASS_m2_04_landing.png` |
| TC-02 | Khách mới nhập SĐT hợp lệ và bấm Nhận ưu đãi | **PASS** | `testing/SCRUM-417/evidence/TC-02_PASS_m2_04_claimed_voucher.png` |
| TC-03 | Gọi lại nhận ưu đãi cùng SĐT định dạng `+84` / `0` (idempotent) | **PASS** | `testing/SCRUM-417/evidence/TC-01_PASS_supabase_db.txt` |
| TC-04 | Xác minh ghi nhận lượt click và `converted_at` trong DB Supabase | **PASS** | `testing/SCRUM-417/evidence/TC-01_PASS_supabase_db.txt` |
| TC-05 | Xác minh trạng thái `referrals.status` chuyển `CONVERTED` trên Supabase | **PASS** | `testing/SCRUM-417/evidence/TC-05_PASS_retest_m2_04_claimed.png, TC-01_PASS_supabase_db.txt` |
| TC-06 | [Luồng lỗi] Chặn tự giới thiệu bằng chính SĐT của người mời | **PASS** | `testing/SCRUM-417/evidence/TC-01_PASS_supabase_db.txt` |
| TC-07 | [Luồng lỗi] Validate SĐT rỗng và SĐT sai định dạng Việt Nam | **PASS** | `testing/SCRUM-417/evidence/TC-01_PASS_m2_04_landing.png` |
| TC-08 | [Luồng lỗi] Mở link với mã giới thiệu không tồn tại (`/r/NOTEXIST999`) | **PASS** | `testing/SCRUM-417/evidence/TC-08_PASS_invalid_code_404.png` |

## 4. Lỗi phát hiện & Dọn dữ liệu kiểm thử
- **SCRUM-636 (Medium — ĐÃ SỬA & RETEST ĐẠT → Done):** Sau PR #133 và migration enum `public.referral_status` trên Supabase, nhận voucher trên M2-04 vừa trả mã `REF-XXXXXX` vừa cập nhật `referrals.status = CONVERTED`.
- Toàn bộ cơ sở kinh doanh thử nghiệm (`QA Sprint3 Retest 1912`), chi nhánh, bản ghi con và 4 tài khoản QA (`qa.cx.*.s3.1912@example.test`) đã được xóa sạch khỏi Supabase sau khi kiểm thử.
