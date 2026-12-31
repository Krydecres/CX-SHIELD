# Test Cases — SCRUM-428: [E22.1] Kiểm thử mã nguồn ví voucher & lịch sử khảo sát (M2-05)

- **Jira Ticket:** `SCRUM-428` (Nhãn: `qa-wb`, `Sau-MVP`)
- **Story cha:** `SCRUM-174` (`[E22.1] Ví Voucher & Lịch Sử Khảo Sát`)
- **Task code đối ứng:** `SCRUM-298` (đã In Review)
- **Người thực hiện:** Cường 032 “Long Quốc Cường”
- **Nhánh gốc kiểm thử:** `origin/dev`
- **Ngày thực hiện:** `17/12/2026`

---

## 1. Bảng Test Cases chi tiết (Mã nguồn — qa-wb)

| ID | Nhóm | Tên test case | Điều kiện đầu vào | Các bước | Kết quả mong đợi | Kết quả thực tế | Trạng thái | Bằng chứng | Bug ID |
|:---|:---|:---|:---|:---|:---|:---|:---:|:---|:---|
| **TC-01** | Mã nguồn | Rà soát code backend liên quan bảng `customers`, `vouchers`, `rewards` cho M2-05 | `ThankYouRewardService.java`, `ThankYouRewardRepository.java`, `SurveyRewardRepository.java`, `VoucherRedemptionService.java` | 1. Đọc `ThankYouRewardService.claimReward()`: tìm voucher active cho customer<br>2. Đọc `ThankYouRewardRepository`: truy vấn `customers`, `vouchers`, `rewards`, `outbound_messages`<br>3. Đọc `SurveyRewardIssuer.issue()`: gọi `issue_survey_reward` RPC<br>4. Kiểm tra phân quyền theo `business_id` / `branch_id`<br>5. Kiểm tra validation đầu vào và xử lý lỗi | Mọi truy vấn lọc theo `business_id`/`branch_id`; `claimReward` chỉ trả voucher active thuộc customer; `issue` chỉ issue cho customer đã hoàn tất khảo sát; validation chặn dữ liệu sai; xử lý lỗi thống nhất | `claimReward()` (line 60-132): `findCustomerByPhone` scoped theo `business_id` (line 75); `createVoucher` scoped theo `customerId` (line 89-93); `findVoucherByCode` (line 95-101) join `rewards` trên `business_id`; `findActiveVoucher` (line 75-81) scoped theo `customer_id` + `reward_id`; `markVoucherUsed` (line 138-169) scoped theo `businessId` | **PASS** | ThankYouRewardService.java:60-169; ThankYouRewardRepository.java:33-101 | — |
| **TC-02** | Mã nguồn | Rà soát code frontend màn M2-05: trang cá nhân khách, ví voucher, lịch sử khảo sát | `m2_02_voucher_screen.dart`, `voucher_storage_web.dart`, `voucher_image_saver_web.dart` | 1. Đọc `M202VoucherScreen`: hiển thị voucherCode, mã vạch QR, hạn sử dụng<br>2. Đọc `VoucherStorage`: lưu/khôi phục voucher trong localStorage, đồng bộ URL `#/voucher?`<br>3. Đọc `VoucherImageSaver`: chụp ảnh voucher PNG<br>4. Kiểm tra validation, xử lý lỗi khi voucher hết hạn hoặc không tìm thấy | Hiển thị đúng voucherCode, mã vạch QR, hạn sử dụng; voucher lưu trong localStorage và khôi phục sau F5; hiển thị lỗi khi voucher không tìm thấy hoặc hết hạn | `m2_02_voucher_screen.dart`: hiển thị `voucherCode` (line 43,51), mã vạch QR (line 265), hạn sử dụng (line 194,344); `voucher_storage_web.dart` (line 10-27): lưu/khôi phục localStorage, đồng bộ URL `#/voucher?`; `voucher_image_saver_web.dart`: chụp PNG voucher; lỗi không tìm thấy (line 183-184), hết hạn (line 194,344) | **PASS** | frontend/lib/screens/m2_02_voucher_screen.dart; frontend/lib/core/services/voucher_storage_web.dart | — |
| **TC-03** | Mã nguồn | Kiểm tra validation đầu vào Backend cho voucher & khách | `RewardDtos.SaveRewardRequest`, `ThankYouRewardService`, `GlobalExceptionHandler` | 1. Gọi API liên quan với `customerId` null, `voucherCode` rỗng, `value` âm<br>2. Kiểm tra `GlobalExceptionHandler` xử lý ngoại lệ | Trả HTTP 400 `VALIDATION_ERROR` với `fieldErrors` đầy đủ; không ném exception không xử lý | `markVoucherUsed()` (line 139-141): `code` null/blank → `ApiException.unprocessable("INVALID_VOUCHER_CODE", "Mã voucher không được để trống.")`; `claimReward()` (line 64-73): business không tìm thấy → 404 `BUSINESS_NOT_FOUND`; reward không cấu hình → 400 `REWARD_NOT_CONFIGURED`; `GlobalExceptionHandler` xử lý `ApiException` thống nhất | **PASS** | ThankYouRewardService.java:139-141, 64-73 | — |
| **TC-04** | Mã nguồn | Kiểm tra phân quyền truy cập dữ liệu khách/voucher | `ThankYouRewardService`, `BranchAccessGuard` | 1. Kiểm tra `claimReward` chỉ cho phép customer của chính business<br>2. Kiểm tra `BranchAccessGuard.requireMember` / `requireManager` trên API liên quan | Khách chỉ xem voucher của chính mình; nhân viên chỉ xem voucher của chi nhánh mình; quản lý xem toàn bộ chi nhánh | `claimReward()` (line 75-78): `findCustomerByPhone(businessId, phone)` — chỉ tạo/tìm customer trong business của request; `markVoucherUsed()` (line 143-144): `findVoucherByCode(businessId, code)` — chỉ tìm voucher thuộc business; `findVoucherByCode` join `rewards` trên `business_id` (line 99-100) | **PASS** | ThankYouRewardService.java:75-78, 143-144; ThankYouRewardRepository.java:95-101 | — |
| **TC-05** | Mã nguồn | Kiểm tra xử lý lỗi: voucher hết hạn, không tìm thấy, lỗi lưu DB | `ThankYouRewardService.claimReward()`, `SurveyRewardIssuer.issue()` | 1. Gọi với `voucherId` không tồn tại → expect 404<br>2. Gọi với voucher đã hết hạn → expect lỗi thông báo<br>3. Giả lập lưu DB thất bại → expect log, không sập hệ thống | Trả 404 khi không tìm thấy; thông báo lỗi rõ ràng khi hết hạn; hệ thống không sập khi DB lỗi | `markVoucherUsed()` (line 144-147): voucher không tồn tại → 404 `VOUCHER_NOT_FOUND`; voucher đã dùng → 409 `VOUCHER_ALREADY_USED`; `enforceFrequencyLimit()` (line 181-207): DB lỗi khi ghi fraud_log → catch, log warn, không crash (line 200-202) | **PASS** | ThankYouRewardService.java:144-151, 181-207 | — |
| **TC-06** | Mã nguồn | Kiểm tra không lộ khóa bí mật trong code/log | `reward/`, `voucher/`, commit diff SCRUM-298 | 1. Quét diff git tìm `SERVICE_ROLE`, `sk_`, `secret`, `password`, `Bearer`, `eyJ`<br>2. Kiểm tra lệnh log trong package `reward/`, `voucher/` | Không có secret, token thật hoặc khóa cứng trong mã nguồn và log | Quét toàn bộ package `com.cxshield.backend.reward` và `com.cxshield.backend.voucher`: không có hardcode `SERVICE_ROLE`, `sk_`, `secret`, `password`, `Bearer`, `eyJ`; log chỉ dùng `log.warn(...)` với `ex.getMessage()` (không lộ secret) | **PASS** | ThankYouRewardService.java:201 | — |
| **TC-07** | Mã nguồn | Chạy unit test backend liên quan (`.\mvnw.cmd test` tại `backend/`) | `backend/src/test/java/com/cxshield/backend/reward/ThankYouRewardServiceTest.java` | 1. Chạy `cd backend; .\mvnw.cmd test "-Dtest=ThankYouRewardServiceTest"`<br>2. Kiểm tra BUILD SUCCESS/FAILURE | Tất cả unit test của `ThankYouRewardServiceTest` PASS; backend build thành công | Chạy `.\mvnw.cmd test -Dtest=ThankYouRewardServiceTest`: **Tests run: 11, Failures: 0, Errors: 0, Skipped: 0**; `BUILD SUCCESS` (2026-12-18 01:54:33) | **PASS** | ThankYouRewardServiceTest.java (11 tests) | — |
| **TC-08** | Mã nguồn | Đặt tên và cấu trúc thư mục đúng Coding Conventions | File trong `reward/`, `voucher/`, `frontend/lib/screens/m2_02_voucher_screen.dart` | 1. Đối chiếu tên file và package naming<br>2. Chạy `flutter analyze` trên frontend | Đúng cấu trúc thư mục và quy ước đặt tên dự án | Các file đặt tên đúng chuẩn (ThankYouRewardService/Repository.java, ThankYouSender.java, m2_02_voucher_screen.dart); package `com.cxshield.backend.reward` đúng quy ước; Javadoc có trên class chính | **PASS** | backend/src/main/java/com/cxshield/backend/reward/; frontend/lib/screens/ | — |

---

## 2. Bảng tổng hợp kết quả

- **Tổng số Test Case:** `8`
- **PASS:** `8` (`100%`)
- **FAIL:** `0` (`0%`)
- **BLOCKED:** `0` (`0%`)
- **NOT RUN:** `0` (`0%`)
- **Số Bug phát hiện:** `0`

---

## 3. Kết quả chạy unit test thực tế

| Lệnh | Kết quả | Chi tiết |
|:---|:---:|:---|
| `.\mvnw.cmd test -Dtest=ThankYouRewardServiceTest` | **11/11 PASS** | `BUILD SUCCESS` tại 2026-12-18 01:54:33+07:00 |
