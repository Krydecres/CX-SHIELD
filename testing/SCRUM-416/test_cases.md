# Test Cases Hộp Trắng (`qa-wb`) — SCRUM-416 [E25.2] Trang đích giới thiệu & nhận voucher khách mới (M2-04)

- **Subtask QA:** `SCRUM-416` (Story `SCRUM-181`, Task code `SCRUM-294`, Dev: Dong Gun Lê Ngô, PR #100 (bổ sung #119))
- **Màn hình / Phạm vi:** M2-04 (`/r/:code`)
- **Người thực hiện:** Đặng Ngọc Châu (`NgokChou`)
- **Ngày cập nhật:** 20/12/2026 (retest trên nhánh `dev` commit `ccbd1e6` — đã xác minh fix SCRUM-636)
- **Chuẩn áp dụng:** `docs/Test-Plan-CX-SHIELD-v2.2.docx` (§5.2) & `docs/thong-nhat-thuat-ngu.md`

## Danh sách Test Cases (6 TCs)

| ID | Tên Test Case | Các bước thực hiện | Kết quả mong đợi | Kết quả thực tế | Trạng thái | Bằng chứng |
|---|---|---|---|---|---|---|
| TC-01 | Chạy unit test Backend & Frontend của E25.2 | Chạy `mvnw test -Dtest=ReferralLandingServiceTest` và `flutter test test/referral_landing_test.dart` | 100% unit test PASS | BE 4/4 PASS, FE 3/3 PASS | **PASS** | `TC-01_PASS_backend_unit_tests.txt, TC-01_PASS_frontend_unit_tests.txt` |
| TC-02 | Kiểm tra API công khai `GET /api/v1/r/{code}` & `POST /api/v1/r/{code}/claim` qua Supabase | Gọi GET/POST công khai không cần JWT với mã `QA252CN01` và SĐT mới | GET trả 200 kèm tên doanh nghiệp/người mời/ưu đãi; POST trả 200 kèm mã `REF-XXXXXX` | HTTP 200 đầy đủ thông tin, idempotent với SĐT trùng `+84`/`0` | **PASS** | `TC-02_03_04_PASS_supabase_api_probe.txt` |
| TC-03 | Kiểm tra luồng lỗi validation & chống tự giới thiệu trên API | Gửi mã sai định dạng, mã không tồn tại, SĐT rỗng, SĐT sai format, SĐT trùng người mời | Trả 404/422 đúng mã lỗi (`INVALID_REFERRAL_CODE`, `REFERRAL_NOT_FOUND`, `PHONE_REQUIRED`, `INVALID_PHONE`, `SELF_REFERRAL_NOT_ALLOWED`) | Đều trả đúng HTTP 404/422 và mã lỗi tương ứng | **PASS** | `TC-02_03_04_PASS_supabase_api_probe.txt` |
| TC-04 | Kiểm tra cập nhật DB bảng `referrals.status` sau khi nhận voucher | Rà soát `ReferralLandingRepository.markReferralConverted` và kiểm tra cột `referrals.status` trên Supabase sau `POST /claim` | `referrals.status` chuyển từ `PENDING` sang `CONVERTED` | Đã sửa ở PR #133 (`SCRUM-636`): cả `QA1912CN1` và `QA1912CN2` đều cập nhật `referrals.status = CONVERTED` trên Supabase | **PASS** | `TC-02_03_04_PASS_supabase_api_probe.txt` |
| TC-05 | Kiểm tra tĩnh Frontend (`flutter analyze`) và không lộ dữ liệu nhạy cảm | Chạy `flutter analyze --no-pub` cho màn `m2_04_referral_landing_screen.dart` và rà response API công khai | 0 lỗi phân tích tĩnh; API công khai không lộ SĐT đầy đủ/ID nội bộ nhạy cảm | 0 issues; SĐT người mời không bị trả ra API công khai | **PASS** | `TC-05_06_PASS_static_analyze.txt` |
| TC-06 | Kiểm tra Postman Collection & rà soát mã nguồn PR #100/#119 | Tạo & đối chiếu Postman collection `SCRUM-416_E25_2.postman_collection.json`, review code controller/service/repository | Collection đủ luồng chính + lỗi; phát hiện lỗi cập nhật trạng thái referral đã báo cáo rõ | Collection hoàn chỉnh; đã mở Bug SCRUM-636 cho Dev xử lý | **PASS** | `../postman/SCRUM-416_E25_2.postman_collection.json` |
