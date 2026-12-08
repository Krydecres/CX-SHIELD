# Bug Reports — SCRUM-309 (Theo mẫu chuẩn Jira — Test Plan v2.0 Mục 9)

- **Project Jira:** `Nhom3QNU (SCRUM)` | **Work type:** `Bug`
- **Labels:** `Sau-MVP` | **Sprint:** `SCRUM Sprint 2`
- **Assignee:** `Cường 032 "Long Quốc Cường"` (người code `SCRUM-257`)
- **Link work item:** `relates to SCRUM-137`, `relates to SCRUM-309` *(riêng lỗi biên dịch `SurveyRewardIssuerTest` đã tạo `SCRUM-546` nên nhớ link `SCRUM-546` vào `SCRUM-137`/`SCRUM-309` thay vì tạo trùng!)*

---

## 1. BUG-SCRUM309-01 — Priority Jira: `Highest` (Critical)

> **Lưu ý chống trùng Bug (Mục 9.1):** Lỗi biên dịch `SurveyRewardIssuerTest.java` đã được báo tại **`SCRUM-546`** — bạn chỉ cần link `SCRUM-546` (`blocks SCRUM-309`, `relates to SCRUM-137`) và tạo bug riêng bên dưới cho phần thiếu unit test D3-12 (hoặc comment bổ sung vào `SCRUM-546`).

- **Summary:** `[E6.1][D3-12] Thiếu hoàn toàn unit/widget test cho màn cấu hình quà tri ân (RewardsPage, RewardApi, RewardController)`
- **Description (Copy thẳng vào Jira):**
```text
Môi trường: dev @ 70bcfeb, Flutter Web, Java 21, Windows 11
Tài khoản / vai trò: N/A (Kiểm thử mã nguồn qa-wb)
Test case phát hiện: TC-01 trong testing/SCRUM-309/test_cases.md

Các bước tái hiện:
1. Kiểm tra commit 202f789 (SCRUM-257) và tìm toàn bộ file test trong frontend/test/ và backend/src/test/.
2. Chạy .\mvnw.cmd test trực tiếp trên origin/dev@70bcfeb.

Kết quả mong đợi:
- Toàn bộ unit test của SCRUM-257 biên dịch và PASS.
- Màn hình quản trị D3-12 (rewards_page.dart, reward_api.dart, reward_models.dart) và RewardController có unit/widget test bao phủ các nhánh chính và biên.

Kết quả thực tế:
1. SurveyRewardIssuerTest.java (tạo bởi SCRUM-257) lỗi biên dịch trên origin/dev (xem SCRUM-546).
2. Toàn bộ 537 dòng code Frontend của D3-12 (rewards_page.dart, reward_api.dart, reward_models.dart) và RewardController.java không có bất kỳ file test nào (0 unit/widget test).

Tần suất: luôn xảy ra (5/5 lần)
Bằng chứng: testing/SCRUM-309/evidence/TC-01_FAIL.txt
Ghi chú: Đã bổ sung bộ kiểm thử QA tại frontend/test/scrum_309_rewards_source_test.dart và backend/src/test/java/com/cxshield/backend/reward/RewardE61*.java trên nhánh test/SCRUM-309-e6-1-rewards.
```

---

## 2. BUG-SCRUM309-02 — Priority Jira: `High`

- **Summary:** `[E6.1][D3-12/RewardService] Cho phép lưu ngày hết hạn expiresAt trong quá khứ và không nhất quán validation value=0 (422 thay vì 400)`
- **Description (Copy thẳng vào Jira):**
```text
Môi trường: dev @ 70bcfeb, Spring Boot 4.0.0, Flutter Web, Windows 11
Tài khoản / vai trò: OWNER / BRANCH_MANAGER
Test case phát hiện: TC-05, TC-12 trong testing/SCRUM-309/test_cases.md

Các bước tái hiện:
1. Gọi POST /api/v1/businesses/{id}/rewards (hoặc mở DatePicker trên D3-12 RewardsPage) và chọn expiresAt = "2020-01-01T00:00:00Z" (ngày trong quá khứ).
2. Gửi POST /api/v1/businesses/{id}/rewards với {"name":"Voucher","type":"FREE_ITEM","value":0}.
3. Chạy kiểm chứng RewardE61SourceTest.testPastExpiryAcceptedAndNullRewardTypeThrowsNpe và RewardE61SecurityTest.valueZeroBypassesBeanValidationAndReachesService.

Kết quả mong đợi:
- Cả Backend và Frontend (DatePicker) từ chối ngày hết hạn trong quá khứ và báo lỗi tiếng Việt rõ ràng.
- value <= 0 bị chặn ngay ở Bean Validation (@Positive) với mã HTTP 400 VALIDATION_ERROR thống nhất.

Kết quả thực tế:
- Backend lưu thành công expiresAt năm 2020 vào bảng rewards; DatePicker trên D3-12 đặt firstDate: DateTime(2000) cho phép chọn ngày quá khứ -> quà lưu xong nhưng issue_survey_reward âm thầm không phát hành (issued=false).
- SaveRewardRequest dùng @PositiveOrZero nên value=0 đi qua tầng validation vào RewardService và trả HTTP 422 thay vì 400.

Tần suất: luôn xảy ra (5/5 lần)
Bằng chứng: testing/SCRUM-309/evidence/TC-05_FAIL.txt, testing/SCRUM-309/evidence/TC-12_FAIL.txt
Ghi chú: File liên quan: RewardDtos.java (dòng 28-30), RewardService.java (dòng 55-67), rewards_page.dart (dòng 262-267).
```

---

## 3. BUG-SCRUM309-03 — Priority Jira: `High`

- **Summary:** `[E6.1][D3-12/Security] Vai trò không có quyền vẫn gọi GET /rewards và thiếu migration RLS tường minh cho bảng public.rewards`
- **Description (Copy thẳng vào Jira):**
```text
Môi trường: dev @ 70bcfeb, Flutter Web, Spring Boot 4.0.0, database/*.sql
Tài khoản / vai trò: CASHIER / BRANCH_MANAGER
Test case phát hiện: TC-03 trong testing/SCRUM-309/test_cases.md

Các bước tái hiện:
1. Đăng nhập tài khoản vai trò CASHIER và mở màn D3-12 (RewardsPage) -> kiểm tra tab Network hoặc chạy scrum_309_rewards_source_test.dart nhóm TC-02 & TC-03.
2. Quét toàn bộ database/*.sql tìm ALTER TABLE public.rewards ENABLE ROW LEVEL SECURITY / CREATE POLICY (chạy RewardE61SourceTest.testDatabaseMigrationsMissingExplicitRewardsRls).
3. Kiểm tra account_models.dart dòng 44 (canManageFunnel cho phép BRANCH_MANAGER sửa cấu hình quà cấp business_id).

Kết quả mong đợi:
- Khi !_canEdit, giao diện D3-12 không được gọi GET /api/v1/businesses/{id}/rewards.
- Thư mục database/ có migration bật RLS và policy phân quyền rõ ràng cho bảng public.rewards.
- Xác định rõ quyền sửa quà cấp toàn chuỗi (chỉ OWNER hay cả BRANCH_MANAGER) thống nhất giữa Frontend và RLS.

Kết quả thực tế:
1. rewards_page.dart (dòng 42-61) không kiểm tra _canEdit trước khi gọi _load() -> vai trò CASHIER vẫn gửi GET /api/v1/businesses/{id}/rewards.
2. Toàn bộ database/*.sql không có câu lệnh ENABLE ROW LEVEL SECURITY / CREATE POLICY cho bảng public.rewards.
3. BRANCH_MANAGER (quản lý 1 chi nhánh) đang được quyền ghi đè cấu hình quà áp dụng cho toàn bộ cơ sở/chuỗi.

Tần suất: luôn xảy ra (5/5 lần)
Bằng chứng: testing/SCRUM-309/evidence/TC-03_FAIL.txt
Ghi chú: File liên quan: rewards_page.dart (dòng 27, 42-61), RewardController.java, database/n6_e6_1_reward_issuance.sql.
```

---

## 4. BUG-SCRUM309-04 — Priority Jira: `Medium`

- **Summary:** `[E6.1][RewardService/API] RewardType.parse(null) ném NPE, update che giấu lỗi quyền thành 404 và DELETE /rewards trả HTTP 500`
- **Description (Copy thẳng vào Jira):**
```text
Môi trường: dev @ 70bcfeb, Java 21, Spring Boot 4.0.0, Windows 11
Tài khoản / vai trò: OWNER / nhân viên đã đăng nhập
Test case phát hiện: TC-05, TC-06 trong testing/SCRUM-309/test_cases.md

Các bước tái hiện:
1. Gọi RewardType.parse(null) -> ném NullPointerException.
2. Gọi RewardService.update() khi Supabase RLS chặn (trả Optional.empty()) -> trả HTTP 404 REWARD_NOT_FOUND.
3. Gửi DELETE /api/v1/businesses/{id}/rewards/{rewardId} kèm JWT hợp lệ (chạy RewardE61SecurityTest.createReturns201Conflict409AndDeleteIsNotSupported).

Kết quả mong đợi:
- RewardType.parse(null) ném ApiException (400/422) rõ ràng thay vì NPE.
- Phân biệt rõ lỗi thiếu quyền (403) và không tìm thấy (404) khi update.
- Nếu chưa hỗ trợ DELETE thì trả HTTP 405 Method Not Allowed với thông báo tiếng Việt (hoặc bổ sung chức năng tạm tắt/xóa quà tri ân).

Kết quả thực tế:
- RewardType.parse(null) ném NullPointerException tại RewardType.java:13.
- RewardService.update() trả cứng 404 cho cả trường hợp thiếu quyền RLS.
- DELETE /api/v1/businesses/{id}/rewards/{rewardId} bị GlobalExceptionHandler (@ExceptionHandler(Exception.class)) biến thành HTTP 500 Internal Server Error kèm thông báo tiếng Anh: "Đã xảy ra lỗi máy chủ: Request method 'DELETE' is not supported".

Tần suất: luôn xảy ra (5/5 lần)
Bằng chứng: testing/SCRUM-309/evidence/TC-05_FAIL.txt, testing/SCRUM-309/evidence/TC-06_FAIL.txt
Ghi chú: File liên quan: RewardType.java (dòng 11-18), RewardService.java (dòng 49-53), GlobalExceptionHandler.java (dòng 64-69).
```

---

## 5. BUG-SCRUM309-05 — Priority Jira: `Medium`

- **Summary:** `[E6.1][D3-12] Danh sách quà không hiển thị điều kiện áp dụng (conditions), thiếu maxLength và Reward.fromJson thiếu null-safety`
- **Description (Copy thẳng vào Jira):**
```text
Môi trường: dev @ 70bcfeb, Flutter Web, Windows 11
Tài khoản / vai trò: OWNER
Test case phát hiện: TC-12 trong testing/SCRUM-309/test_cases.md

Các bước tái hiện:
1. Tạo quà tri ân có nhập "Điều kiện áp dụng" (ví dụ "Chỉ áp dụng thứ 2 - thứ 6") trên màn D3-12.
2. Quan sát danh sách quà hiển thị (_RewardListTile) hoặc chạy scrum_309_rewards_source_test.dart nhóm TC-12.
3. Kiểm tra TextFormField tên quà / điều kiện áp dụng trong _RewardFormDialog (dòng 318-388) và Reward.fromJson khi value=null.

Kết quả mong đợi:
- _RewardListTile hiển thị đầy đủ điều kiện áp dụng (khi khác null/rỗng).
- Form có maxLength (255 cho tên quà, 2000 cho điều kiện) khớp SaveRewardRequest backend; lỗi API hiển thị message thân thiện thay vì e.toString().
- Reward.fromJson kiểm tra null an toàn, không ném TypeError.

Kết quả thực tế:
- _RewardListTile (rewards_page.dart:191-206) chỉ hiển thị Loại quà, Giá trị, Số lượng, Hạn dùng — bỏ sót hoàn toàn conditions.
- DropdownButtonFormField (rewards_page.dart:325) thiếu isExpanded: true gây lỗi "A RenderFlex overflowed by 36 pixels on the right" trong dialog thêm/sửa quà.
- TextFormField không đặt maxLength; catch (e) in trực tiếp e.toString(); Reward.fromJson ném TypeError khi value=null hoặc thiếu trường bắt buộc.

Tần suất: luôn xảy ra (5/5 lần)
Bằng chứng: testing/SCRUM-309/evidence/TC-12_FAIL.txt
Ghi chú: File liên quan: frontend/lib/features/d6_01_rewards/rewards_page.dart (dòng 76, 191-206, 295, 318-388), frontend/lib/features/d6_01_rewards/reward_models.dart (dòng 16-28).
```
