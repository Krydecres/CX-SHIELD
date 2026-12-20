# Báo Cáo Kiểm Thử Hộp Trắng (`qa-wb`) — SCRUM-416 [E25.2] Trang đích giới thiệu & nhận voucher khách mới (M2-04)

## 1. Thông tin chung
- **Subtask QA:** `SCRUM-416` | **Story:** `SCRUM-181` | **Task code:** `SCRUM-294` (Dong Gun Lê Ngô, PR #100 (bổ sung #119))
- **Người kiểm thử:** Đặng Ngọc Châu (`NgokChou`) | **Ngày:** 20/12/2026 (retest PASS sau PR #133)
- **Môi trường:** Backend Spring Boot (`localhost:8080`) kết nối Supabase thật (`rpfuwnwanlbovozkykee`), Flutter 3.47.3, commit `dev@ccbd1e6`
- **Kết quả Unit Test:** Backend `ReferralLandingServiceTest (4/4 PASS)`; Frontend `m2_04_referral_landing_test.dart (3/3 PASS)`
- **Postman Collection:** `testing/SCRUM-416/postman/SCRUM-416_E25_2.postman_collection.json`

## 2. Tổng hợp kết quả
| Tổng test case | PASS | FAIL | BLOCKED | Trạng thái đề xuất |
|---:|---:|---:|---:|---|
| **6** | **6** | **0** | **0** | Done (đã retest PASS SCRUM-636) |

## 3. Chi tiết kết quả & bằng chứng
| ID | Tên Test Case | Trạng thái | Bằng chứng |
|---|---|---|---|
| TC-01 | Chạy unit test Backend & Frontend của E25.2 | **PASS** | `testing/SCRUM-416/evidence/TC-01_PASS_backend_unit_tests.txt, TC-01_PASS_frontend_unit_tests.txt` |
| TC-02 | Kiểm tra API công khai `GET /api/v1/r/{code}` & `POST /api/v1/r/{code}/claim` qua Supabase | **PASS** | `testing/SCRUM-416/evidence/TC-02_03_04_PASS_supabase_api_probe.txt` |
| TC-03 | Kiểm tra luồng lỗi validation & chống tự giới thiệu trên API | **PASS** | `testing/SCRUM-416/evidence/TC-02_03_04_PASS_supabase_api_probe.txt` |
| TC-04 | Kiểm tra cập nhật DB bảng `referrals.status` sau khi nhận voucher | **PASS** | `testing/SCRUM-416/evidence/TC-02_03_04_PASS_supabase_api_probe.txt` |
| TC-05 | Kiểm tra tĩnh Frontend (`flutter analyze`) và không lộ dữ liệu nhạy cảm | **PASS** | `testing/SCRUM-416/evidence/TC-05_06_PASS_static_analyze.txt` |
| TC-06 | Kiểm tra Postman Collection & rà soát mã nguồn PR #100/#119 | **PASS** | `testing/SCRUM-416/evidence/../postman/SCRUM-416_E25_2.postman_collection.json` |

## 4. Lỗi phát hiện & Ghi chú
- **SCRUM-636 (Medium — ĐÃ SỬA & RETEST ĐẠT → Done):** Sau khi áp dụng PR #133 và migration enum `public.referral_status` (`CONVERTED`) trên Supabase, `referrals.status` đã cập nhật chính xác từ `PENDING` sang `CONVERTED` ngay sau khi khách mới claim voucher.
- Toàn bộ dữ liệu kiểm thử (`QA Sprint3 Retest 1912` và 4 tài khoản QA) đã được xóa sạch khỏi Supabase sau khi hoàn tất.
