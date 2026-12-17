# Test Report — SCRUM-311: [E6.1] Kiểm thử tự động cấu hình quà tri ân

- **Mã task Jira:** `SCRUM-311` (`qa-auto`, `Sau-MVP`)
- **Story cha:** `SCRUM-137` (`[E6.1] Cấu hình Quà Tri Ân: voucher hoặc Quà Hiện vật / Giảm Bill Tức thì`)
- **Task code kiểm thử:** `SCRUM-257` (`origin/dev@70bcfeb`)
- **Nhánh kiểm thử:** `test/SCRUM-311-e6-1-rewards-auto`
- **Người thực hiện:** Dong Gun Lê Ngô
- **Ngày lập báo cáo:** `09/12/2026`
- **Quy chuẩn áp dụng:** Test Plan CX-SHIELD v2.0 (07/12/2026)

---

## 1. Mục tiêu và phạm vi kiểm thử tự động

Xây dựng và thực thi bộ kiểm thử tự động (`qa-auto`), smoke test và kiểm thử hồi quy cho luồng chính màn hình **D3-12: Cấu hình quà tri ân (E6.1)** — bao gồm tạo mới/cập nhật 4 loại quà (`DISCOUNT_PERCENT`, `FREE_ITEM`, `GIFT`, `DISCOUNT_AMOUNT`), phát hành quà tự động sau khảo sát không phụ thuộc số sao, validation đầu vào và phân quyền vai trò — không hardcode secrets hay tài khoản production.

---

## 2. Bộ Test Scripts Automation đã xây dựng

1. **Backend Automation (Spring Boot + MockMvc + JUnit 5):**
   - `backend/src/test/java/com/cxshield/backend/reward/RewardE61AutomationTest.java` (5 test methods phủ `TC-01` đến `TC-05`)
2. **Frontend Automation (Flutter Widget E2E + MockClient):**
   - `frontend/test/scrum_311_rewards_automation_test.dart` (3 test widget E2E phủ `TC-06` đến `TC-08`)

---

## 3. Bảng tổng hợp kết quả thực thi

### 3.1. Tổng hợp Test Cases (`test_cases.md`)

| Chỉ số | Số lượng | Tỷ lệ |
| :--- | :---: | :---: |
| **Tổng số Test Case** | **10** | **100%** |
| **PASS** | **10** | **100%** |
| **FAIL** | **0** | **0%** |
| **BLOCKED** | **0** | **0%** |
| **Bug phát hiện mới** | **0** *(tái hiện 2 bug đã mở: `SCRUM-546`, `SCRUM-566`)* | — |

### 3.2. Kết quả chạy lệnh thực tế (Bằng chứng trong `testing/SCRUM-311/evidence/`)

| Hạng mục | Lệnh thực thi | Kết quả thực tế | File bằng chứng |
| :--- | :--- | :---: | :--- |
| **Backend Automation (`TC-01..05`)** | `cd backend; .\mvnw.cmd test "-Dtest=RewardE61AutomationTest"` | **5/5 PASS** (`BUILD SUCCESS`, 39.2s) | `evidence/TC-01_to_TC-05_backend_auto.txt` |
| **Backend Regression (`TC-09`)** | `cd backend; .\mvnw.cmd test` | **612/612 PASS** (`BUILD SUCCESS`, 1m09s) | `evidence/TC-09_backend_regression.txt` |
| **Frontend Automation (`TC-06..08`)** | `cd frontend; flutter test test/scrum_311_rewards_automation_test.dart --reporter expanded` | **3/3 PASS** (`All tests passed!`, 2s) | `evidence/TC-06_to_TC-08_frontend_auto.txt` |
| **Frontend Regression (`TC-10`)** | `cd frontend; flutter test` | **358/358 PASS** (`All tests passed!`, 1m04s) | `evidence/TC-10_frontend_regression.txt` |

---

## 4. Ghi nhận về các Bug liên quan đã tồn tại (không tạo trùng)

1. **`SCRUM-546` (`Highest`)**: Trên nhánh `origin/dev@70bcfeb`, file `SurveyRewardIssuerTest.java:34,52` bị lỗi biên dịch `int cannot be converted to java.lang.Long`. Để chạy được bộ automation và hồi quy 612 tests trên nhánh test này, Tester chỉ mở khóa tối thiểu 2 literal `1L`/`0L` trong file test, **không sửa mã nguồn production**.
2. **`SCRUM-566` (`Medium`)**: Khi mở dialog tạo/chỉnh sửa quà trên `RewardsPage` ở tỉ lệ chữ chuẩn `1.0`, `DropdownButtonFormField` tại `rewards_page.dart:325` (thiếu `isExpanded: true`) tiếp tục tái hiện lỗi `A RenderFlex overflowed by 36 pixels on the right`.

---

## 5. Kết luận

- Toàn bộ **10/10 test case automation, smoke và hồi quy** của **`SCRUM-311`** đã đạt **PASS** với bằng chứng log chạy thật (**612/612** Backend + **358/358** Frontend).
- Chuyển **`SCRUM-311`** sang **`In Review`** và đính kèm đầy đủ link Test cases, Test scripts, Test report và Bằng chứng trên Jira theo đúng Test Plan CX-SHIELD v2.0.
