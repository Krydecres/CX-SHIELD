# Báo Cáo Kiểm Thử Hộp Trắng (`qa-wb`) — SCRUM-416 [E25.2] Trang đích giới thiệu & nhận voucher khách mới (M2-04)

## 1. Thông tin chung
- **Subtask QA:** `SCRUM-416` | **Story:** `SCRUM-181` | **Task code:** `SCRUM-294` (Dong Gun Lê Ngô, PR #100 (bổ sung #119))
- **Người kiểm thử:** Đặng Ngọc Châu (`NgokChou`) | **Ngày:** 18/12/2026
- **Môi trường:** Backend Spring Boot (`localhost:8080`) kết nối Supabase thật (`rpfuwnwanlbovozkykee`), Flutter 3.47.3, commit `dev@54799fc`
- **Kết quả Unit Test:** Backend `ReferralLandingServiceTest (4/4 PASS)`; Frontend `referral_landing_test.dart (3/3 PASS)`
- **Postman Collection:** `testing/SCRUM-416/postman/SCRUM-416_E25_2.postman_collection.json`

## 2. Tổng hợp kết quả
| Tổng test case | PASS | FAIL | BLOCKED | Trạng thái đề xuất |
|---:|---:|---:|---:|---|
| **6** | **5** | **1** | **0** | In Review (còn 1 bug Medium SCRUM-636) |

## 3. Chi tiết kết quả & bằng chứng
| ID | Tên Test Case | Trạng thái | Bằng chứng |
|---|---|---|---|
| TC-01 | Chạy unit test Backend & Frontend của E25.2 | **PASS** | `testing/SCRUM-416/evidence/TC-01_PASS_backend_unit_tests.txt, TC-01_PASS_frontend_unit_tests.txt` |
| TC-02 | Kiểm tra API công khai `GET /api/v1/r/{code}` & `POST /api/v1/r/{code}/claim` qua Supabase | **PASS** | `testing/SCRUM-416/evidence/TC-02_03_04_PASS_supabase_api_probe.txt` |
| TC-03 | Kiểm tra luồng lỗi validation & chống tự giới thiệu trên API | **PASS** | `testing/SCRUM-416/evidence/TC-02_03_04_PASS_supabase_api_probe.txt` |
| TC-04 | Kiểm tra cập nhật DB bảng `referrals.status` sau khi nhận voucher | **FAIL** | `testing/SCRUM-416/evidence/TC-02_03_04_PASS_supabase_api_probe.txt` |
| TC-05 | Kiểm tra tĩnh Frontend (`flutter analyze`) và không lộ dữ liệu nhạy cảm | **PASS** | `testing/SCRUM-416/evidence/TC-05_06_PASS_static_analyze.txt` |
| TC-06 | Kiểm tra Postman Collection & rà soát mã nguồn PR #100/#119 | **PASS** | `testing/SCRUM-416/evidence/../postman/SCRUM-416_E25_2.postman_collection.json` |

## 4. Lỗi phát hiện & Ghi chú
- SCRUM-636 (Medium): `ReferralLandingRepository.markReferralConverted` nuốt `DatabaseException` do cập nhật cột không tồn tại (`referee_voucher_id`, `updated_at`), khiến `referrals.status` luôn giữ `PENDING` dù claim thành công.
- *Ghi chú môi trường Sprint 3:* Trong quá trình chuẩn bị dữ liệu kiểm thử, phát hiện thêm lỗi hồi quy `SCRUM-637` (Highest — `POST /api/v1/surveys/rate` trả 502 do thiếu hàm `award_loyalty_points` từ `SCRUM-296`) và `SCRUM-638` (Highest — thiếu bảng `compensation_requests` từ `SCRUM-300`); cả hai đã được mở Bug gán cho Huỳnh Gia Phong.
- Toàn bộ dữ liệu kiểm thử (`QA Sprint3 1812` và 4 tài khoản QA) đã được xóa sạch khỏi Supabase sau khi hoàn tất.
