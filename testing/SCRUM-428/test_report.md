# Test Report — SCRUM-428: [E22.1] Kiểm thử mã nguồn ví voucher & lịch sử khảo sát (M2-05)

- **Mã task Jira:** `SCRUM-428` (`qa-wb`, `Sau-MVP`)
- **Story cha:** `SCRUM-174` (`[E22.1] Ví Voucher & Lịch Sử Khảo Sát`)
- **Task code kiểm thử:** `SCRUM-298` (đã In Review)
- **Người thực hiện:** Cường 032 “Long Quốc Cường”
- **Ngày lập báo cáo:** `17/12/2026`
- **Nhánh kiểm thử:** `origin/dev`

---

## 1. Mục tiêu và phạm vi kiểm thử

Kiểm thử mã nguồn hộp trắng (`qa-wb`) cho chức năng ví voucher & lịch sử khảo sát (**M2-05 / E22.1**) trên nhánh `origin/dev`, bao gồm:

- Backend: `ThankYouRewardService`, `ThankYouRewardRepository`, `SurveyRewardRepository`, `SurveyRewardIssuer`, `VoucherRedemptionService`, `RewardDtos`, `GlobalExceptionHandler`, `BranchAccessGuard`
- Frontend: `M202VoucherScreen` (`m2_02_voucher_screen.dart`), `VoucherStorage`, `VoucherImageSaver`
- Database: bảng `customers`, `vouchers`, `rewards`, `outbound_messages`, `survey_responses`

---

## 2. Môi trường kiểm thử

| Thành phần | Cấu hình |
|:---|:---|
| **Hệ điều hành** | Windows 11 (PowerShell 5.1) |
| **Backend** | Java 21, Spring Boot 4.0.0, Maven Wrapper |
| **Frontend** | Flutter SDK, Dart `>=3.13.2` |
| **Công cụ** | JUnit 5, Mockito, Spring MockMvc + JWT, `flutter_test`, `flutter analyze` |
| **CSDL** | Supabase Postgres (bảng `customers`, `vouchers`, `rewards`) |

---

## 3. Bảng tổng hợp kết quả

| Chỉ số | Số lượng | Tỷ lệ |
|:---|:---:|:---:|
| **Tổng số Test Case** | **8** | **100%** |
| **PASS** | **8** | **100%** |
| **FAIL** | **0** | **0%** |
| **BLOCKED** | **0** | **0%** |
| **NOT RUN** | **0** | **0%** |
| **Tổng số Bug phát hiện** | **0** | — |

---

## 4. Kết quả theo nhóm kiểm thử

1. **TC-01 (Backend code customers/vouchers/rewards) — PASS:** `claimReward()` scop theo `business_id`; `findVoucherByCode()` join `rewards` trên `business_id`; `findActiveVoucher()` scop theo `customer_id` + `reward_id`; `markVoucherUsed()` scop theo `businessId`.
2. **TC-02 (Frontend M2-05 voucher screen) — PASS:** `m2_02_voucher_screen.dart` hiển thị `voucherCode`, mã vạch QR, hạn sử dụng; `VoucherStorage` lưu/khôi phục localStorage + đồng bộ URL `#/voucher?`; `VoucherImageSaver` chụp PNG; lỗi không tìm thấy/hết hạn được xử lý.
3. **TC-03 (Validation đầu vào) — PASS:** `markVoucherUsed()` chặn `code` rỗng (422 `INVALID_VOUCHER_CODE`); `claimReward()` chặn business không tìm thấy (404) và reward không cấu hình (400).
4. **TC-04 (Phân quyền truy cập) — PASS:** `findCustomerByPhone(businessId, phone)` chỉ trong business của request; `findVoucherByCode(businessId, code)` join `rewards` trên `business_id`.
5. **TC-05 (Xử lý lỗi) — PASS:** Voucher không tồn tại → 404 `VOUCHER_NOT_FOUND`; voucher đã dùng → 409 `VOUCHER_ALREADY_USED`; DB lỗi khi ghi fraud_log → catch, log warn, không crash.
6. **TC-06 (Bảo mật không lộ secret) — PASS:** Không phát hiện hardcode secret/token trong package `reward/` và `voucher/`.
7. **TC-07 (Chạy unit test backend) — PASS:** `ThankYouRewardServiceTest` **11/11 PASS**, `BUILD SUCCESS` (2026-12-18 01:54:33).
8. **TC-08 (Coding Conventions) — PASS:** Tên file và package đúng chuẩn; Javadoc có trên class chính.

---

## 5. Danh sách Bug phát hiện

| Mã theo dõi | Summary chuẩn Jira | Mức độ | Trạng thái | TC liên kết |
|:---|:---|:---:|:---:|:---:|
| — | — | — | — | — |

> Không phát hiện bug nào. Tất cả 8 test case PASS.

---

## 6. Liên kết scripts & bằng chứng

- **Test cases:** [test_cases.md](test_cases.md)
- **Test scripts:** [test_scripts.md](test_scripts.md)
- **Thư mục bằng chứng:** [evidence/](evidence/) (không cần chụp ảnh, kiểm thử mã nguồn)
- **Unit test report:** `backend/target/surefire-reports/com.cxshield.backend.reward.ThankYouRewardServiceTest.txt`

---

## 7. Comment mẫu dán lên Jira (SCRUM-428)

```
Kiểm thử mã nguồn SCRUM-428 (qa-wb, E22.1 M2-05) hoàn thành trên nhánh origin/dev.

Tổng số Test Case: 8
PASS: 8 | FAIL: 0 | NOT RUN: 0
Số Bug phát hiện: 0

Chi tiết:
- TC-01 Backend code customers/vouchers/rewards: PASS
- TC-02 Frontend M2-05 voucher screen: PASS
- TC-03 Validation đầu vào: PASS
- TC-04 Phân quyền truy cập: PASS
- TC-05 Xử lý lỗi voucher hết hạn/không tìm thấy: PASS
- TC-06 Bảo mật không lộ secret: PASS
- TC-07 Chạy unit test ThankYouRewardServiceTest: 11/11 PASS (BUILD SUCCESS)
- TC-08 Coding Conventions: PASS

Link artifacts: testing/SCRUM-428/
```
