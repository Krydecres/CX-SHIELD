# Test Report — SCRUM-309: [E6.1] Kiểm thử mã nguồn cấu hình quà tri ân

- **Mã task Jira:** `SCRUM-309` (`qa-wb`, `Sau-MVP`, Story point: `3`)
- **Story cha:** `SCRUM-137` (`[E6.1] Cấu hình Quà Tri Ân: voucher ...`)
- **Task code kiểm thử:** `SCRUM-257` (commit `202f789` & bản vá `064d9a8`)
- **Commit kiểm thử trên `origin/dev`:** `70bcfeb`
- **Nhánh kiểm thử:** `test/SCRUM-309-e6-1-rewards`
- **Người thực hiện:** Dong Gun Lê Ngô
- **Ngày lập báo cáo:** `08/12/2026`
- **Quy chuẩn áp dụng:** Test Plan CX-SHIELD v2.0 (07/12/2026)

---

## 1. Mục tiêu và phạm vi kiểm thử

Kiểm thử mã nguồn hộp trắng (`qa-wb`) cho chức năng cấu hình quà tri ân (**D3-12 / E6.1**) trên nhánh `origin/dev@70bcfeb`, bao gồm:
- Backend: `RewardController`, `RewardService`, `RewardRepository`, `RewardType`, `RewardDtos`, `SurveyRewardIssuer`, `SurveyRewardRepository`, `GlobalExceptionHandler`, `SecurityConfig`.
- Frontend: `RewardsPage` (`d6_01_rewards/rewards_page.dart`), `RewardApi`, `RewardModels`, phân quyền `Membership.canManageFunnel`.
- Database: `database/n6_e6_1_reward_issuance.sql` và rà soát RLS bảng `public.rewards`.

---

## 2. Môi trường kiểm thử (Theo Test Plan Mục 12)

| Thành phần | Cấu hình |
| :--- | :--- |
| **Hệ điều hành** | Windows 11 (PowerShell 5.1) |
| **Backend** | Java 21 target (JDK 25.0.4.1), Spring Boot 4.0.0, Maven Wrapper |
| **Frontend** | Flutter SDK (`flutter test`, `flutter analyze`), Dart `>=3.13.2` |
| **Công cụ** | JUnit 5, Mockito, Spring MockMvc + JWT, `flutter_test`, Postman Collection (`postman/scrum_309_e6_1_rewards.postman_collection.json`) |

---

## 3. Bảng tổng hợp kết quả

### 3.1. Kết quả Test Cases (`test_cases.md`)

| Chỉ số | Số lượng | Tỷ lệ |
| :--- | :---: | :---: |
| **Tổng số Test Case** | **12** | **100%** |
| **PASS** | **7** | **58.3%** |
| **FAIL** | **5** | **41.7%** |
| **BLOCKED** | **0** | **0%** |
| **NOT RUN** | **0** | **0%** |
| **Tổng số Bug phát hiện** | **5** | — |

### 3.2. Kết quả chạy Automation & Unit Tests thực tế

| Hạng mục chạy | Lệnh thực thi | Kết quả | Chi tiết |
| :--- | :--- | :---: | :--- |
| **Baseline Backend (`origin/dev@70bcfeb`)** | `cd backend; .\mvnw.cmd test` | **BUILD FAILURE** | Lỗi biên dịch `SurveyRewardIssuerTest.java:34,52` (`int cannot be converted to java.lang.Long`) → **`BUG-SCRUM309-01`** |
| **Baseline Frontend (`SCRUM-257`)** | Tìm file test `d6_01_rewards/` | **0 test** | Chưa có unit/widget test nào cho `RewardsPage`, `RewardApi`, `RewardModels` → **`BUG-SCRUM309-01`** |
| **QA Backend mới (SCRUM-309)** | `cd backend; .\mvnw.cmd test "-Dtest=RewardE61SourceTest,RewardE61SecurityTest"` | **9/9 PASS** | `RewardE61SourceTest` (5) + `RewardE61SecurityTest` (4) — `BUILD SUCCESS` |
| **Mục tiêu E6.1 Backend** | `cd backend; .\mvnw.cmd test "-Dtest=RewardE61SourceTest,RewardE61SecurityTest,RewardServiceTest,SurveyRewardIssuerTest"` | **16/16 PASS** | `BUILD SUCCESS` *(sau mở khóa tạm 2 literal `1L/0L` trong file test, không sửa mã nguồn production)* |
| **QA Frontend mới (SCRUM-309)** | `cd frontend; flutter test test/scrum_309_rewards_source_test.dart` | **9/9 PASS** | `All tests passed!` · `flutter analyze` đạt 0 lỗi / 0 cảnh báo |

---

## 4. Kết quả theo nhóm kiểm thử (`Mã nguồn — qa-wb`)

1. **Độ phủ nhánh & Unit Test (`TC-01` — FAIL):** `SurveyRewardIssuerTest.java` (tạo bởi `SCRUM-257`) bị lỗi biên dịch trên `dev`; toàn bộ màn hình quản trị D3-12 (`rewards_page.dart`, `reward_api.dart`, `reward_models.dart`) chưa có unit/widget test nào.
2. **Phân quyền & RLS (`TC-02` PASS, `TC-03` FAIL):** API `/rewards` yêu cầu JWT (chặn 401 tốt) và D3-12 ẩn nút thao tác với `CASHIER`. Tuy nhiên `_onSessionChanged()` vẫn gọi `GET /api/v1/businesses/{id}/rewards` dù `!_canEdit`; `BRANCH_MANAGER` có quyền sửa quà áp dụng toàn chuỗi; repo `database/*.sql` thiếu migration bật RLS/policy cho `public.rewards`.
3. **Validation đầu vào & Mã lỗi HTTP (`TC-04` PASS, `TC-05` FAIL, `TC-06` FAIL):** Bean Validation chặn tốt `name` rỗng, `value` âm, `quantityLimit <= 0`, `conditions > 2000` với HTTP 400. Tuy nhiên còn thiếu chặn `expiresAt` quá khứ, `value=0` lọt qua `@PositiveOrZero` trả 422 thay vì 400, `RewardType.parse(null)` ném `NullPointerException`, `update()` gộp lỗi thiếu quyền thành 404, chưa hỗ trợ xóa/tắt quà và gọi `DELETE` trả **HTTP 500** kèm lỗi tiếng Anh.
4. **An toàn bí mật & Coding Conventions (`TC-07` PASS, `TC-08` PASS):** Không phát hiện lộ khóa bí mật trong code/diff/log; cấu trúc thư mục & đặt tên đạt chuẩn.
5. **Logic cấu hình `rewards` & Giao diện D3-12 (`TC-09`, `TC-10`, `TC-11` PASS; `TC-12` FAIL):** Luồng chuẩn hóa ghi `rewards`, unique index 1 quà/cơ sở, 4 loại quà và form thêm/sửa trên D3-12 hoạt động ổn. Còn lỗi UX `_RewardListTile` không hiển thị `conditions`, `DatePicker` cho chọn ngày từ năm 2000, thiếu `maxLength` 255/2000 và `Reward.fromJson` thiếu null-safety.

---

## 5. Danh sách Bug phát hiện (Chi tiết mẫu Jira tại [bug_reports.md](bug_reports.md))

| Mã theo dõi | Summary chuẩn Jira (Mục 9.2) | Mức độ / Priority Jira | Trạng thái | TC liên kết |
| :--- | :--- | :---: | :---: | :---: |
| **BUG-SCRUM309-01** | `[E6.1][Tests] Lỗi biên dịch SurveyRewardIssuerTest trên dev và thiếu hoàn toàn unit/widget test cho màn D3-12 RewardsPage` | Critical / **Highest** | Confirmed *(trùng phần biên dịch với `SCRUM-546`)* | `TC-01` |
| **BUG-SCRUM309-02** | `[E6.1][D3-12/RewardService] Cho phép lưu ngày hết hạn expiresAt trong quá khứ và không nhất quán validation value=0 (422 thay vì 400)` | High / **High** | Confirmed (Chờ tạo Jira) | `TC-05`, `TC-12` |
| **BUG-SCRUM309-03** | `[E6.1][D3-12/Security] Vai trò không có quyền vẫn gọi GET /rewards và thiếu migration RLS tường minh cho bảng public.rewards` | High / **High** | Confirmed (Chờ tạo Jira) | `TC-03` |
| **BUG-SCRUM309-04** | `[E6.1][RewardService/API] RewardType.parse(null) ném NPE, update che giấu lỗi quyền thành 404 và DELETE /rewards trả HTTP 500` | Medium / **Medium** | Confirmed (Chờ tạo Jira) | `TC-05`, `TC-06` |
| **BUG-SCRUM309-05** | `[E6.1][D3-12] Danh sách quà không hiển thị điều kiện áp dụng (conditions), thiếu maxLength và Reward.fromJson thiếu null-safety` | Medium / **Medium** | Confirmed (Chờ tạo Jira) | `TC-12` |

---

## 6. Liên kết Scripts & Bằng chứng

- **Test cases:** [test_cases.md](test_cases.md)
- **Bug reports (mẫu Jira Mục 9.3):** [bug_reports.md](bug_reports.md)
- **Postman collection & environment:** [postman/scrum_309_e6_1_rewards.postman_collection.json](postman/scrum_309_e6_1_rewards.postman_collection.json) · [postman/cx_shield_dev.postman_environment.json](postman/cx_shield_dev.postman_environment.json)
- **Thư mục bằng chứng (`TC-01` → `TC-12`):** [evidence/](evidence/)
- **Automation scripts:**
  - [RewardE61SourceTest.java](../../backend/src/test/java/com/cxshield/backend/reward/RewardE61SourceTest.java)
  - [RewardE61SecurityTest.java](../../backend/src/test/java/com/cxshield/backend/reward/RewardE61SecurityTest.java)
  - [scrum_309_rewards_source_test.dart](../../frontend/test/scrum_309_rewards_source_test.dart)

---

## 7. Kết luận (Đối chiếu điều kiện kết thúc — Test Plan Mục 10.2)

- **Trạng thái nghiệm thu Story `SCRUM-137` (E6.1):** **CHƯA ĐẠT điều kiện kết thúc (Mục 10.2)** do còn **1 bug Critical (`Highest`)** và **2 bug High (`High`)** đang mở.
- **Lưu ý tránh tạo bug trùng (Test Plan Mục 9.1):** Phần lỗi biên dịch `SurveyRewardIssuerTest.java` trong `BUG-SCRUM309-01` đã có bug `SCRUM-546`; chỉ cần comment bổ sung bằng chứng vào `SCRUM-546` hoặc tạo bug mới tập trung vào việc thiếu unit test cho D3-12 + 4 bug riêng biệt `BUG-SCRUM309-02` → `05`.
