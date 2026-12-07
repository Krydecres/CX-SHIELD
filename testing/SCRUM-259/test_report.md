# Test Report — SCRUM-259: [E6.2] Kiểm thử mã nguồn màn nhận và lưu voucher

- **Mã task Jira:** `SCRUM-259` (`qa-wb`, `Sau-MVP`)
- **Story cha:** `SCRUM-138` (`[E6.2] Màn hình Nhận & Lưu voucher`)
- **Task code kiểm thử:** `SCRUM-258` (commit `7230ef5`, kèm luồng cấp quà `SCRUM-257` `202f789` và bản vá `064d9a8`)
- **Commit kiểm thử trên `origin/dev`:** `41c0795`
- **Nhánh kiểm thử:** `test/SCRUM-259-e6-2-voucher`
- **Người thực hiện:** Dong Gun Lê Ngô
- **Ngày lập báo cáo:** `07/12/2026`
- **Tài liệu quy chuẩn áp dụng:** Test Plan CX-SHIELD v2.0 (07/12/2026) — Mục 5.2, 6, 7.3, 9, 10.2, 11.2

---

## 1. Mục tiêu và phạm vi kiểm thử

Thực hiện kiểm thử mã nguồn (White-box QA — `qa-wb`) cho tính năng nhận và lưu voucher (**E6.2 / M2-02**) trên nhánh `origin/dev` (`41c0795`), kiểm tra đủ 6 mục bắt buộc của Test Plan v2.0 (độ phủ nhánh & unit test, phân quyền cơ sở/chi nhánh & RLS, kiểm tra dữ liệu đầu vào ở backend, mã lỗi HTTP & xử lý ngoại lệ, không lộ khóa bí mật, Coding Conventions) cùng toàn bộ logic hiển thị/đếm ngược/lưu voucher trên Flutter và dữ liệu ghi vào bảng `public.vouchers`.

---

## 2. Môi trường & Công cụ kiểm thử (Theo Test Plan mục 12)

| Thành phần | Cấu hình thực tế |
| :--- | :--- |
| **Hệ điều hành** | Windows 11 (PowerShell 5.1) |
| **Backend** | Java 21 target (JDK 25.0.4.1), Spring Boot 4.0.0, Maven Wrapper (`backend/mvnw.cmd`) |
| **Frontend** | Flutter SDK (`flutter test`, `flutter analyze`), Dart SDK `>=3.13.2` |
| **Công cụ kiểm thử** | JUnit 5, Mockito, Spring MockMvc + JWT, `flutter_test`, Postman Collection (`postman/scrum_259_e6_2_voucher.postman_collection.json`) |
| **Dữ liệu kiểm thử** | Mock / fixture cục bộ & rà soát tĩnh migration `database/*.sql`; không dùng secret hoặc dữ liệu production |

---

## 3. Bảng tổng hợp kết quả kiểm thử

### 3.1. Tổng hợp Test Cases (`test_cases.md`)

| Chỉ số | Số lượng | Tỷ lệ |
| :--- | :---: | :---: |
| **Tổng số Test Case** | **14** | **100%** |
| **PASS** | **7** | **50.0%** |
| **FAIL** | **7** | **50.0%** |
| **BLOCKED** | **0** | **0%** |
| **NOT RUN** | **0** | **0%** |
| **Tổng số Bug phát hiện** | **6** | — |

### 3.2. Kết quả chạy Automation & Unit Tests thực tế

| Lần chạy | Lệnh thực thi | Kết quả | Chi tiết |
| :--- | :--- | :---: | :--- |
| **Baseline Backend (`origin/dev@41c0795`)** | `cd backend; .\mvnw.cmd test "-Dtest=SurveyRewardIssuerTest,..."` | **BUILD FAILURE** | Lỗi biên dịch tại `SurveyRewardIssuerTest.java:34,52` (`int cannot be converted to java.lang.Long`) → **`BUG-SCRUM259-01`** |
| **Baseline Frontend (`origin/dev@41c0795`)** | `cd frontend; flutter test test/m2_02_voucher_screen_test.dart ...` | **PASS** | 14/14 PASS (`m2_02_voucher_screen_test.dart` chỉ có 2 test case cơ bản) |
| **Script QA mới — Backend (SCRUM-259)** | `cd backend; .\mvnw.cmd test "-Dtest=VoucherE62SourceTest,VoucherE62SecurityTest"` | **14/14 PASS** | `VoucherE62SourceTest` (11) + `VoucherE62SecurityTest` (3) — `BUILD SUCCESS` |
| **Script QA mới — Frontend (SCRUM-259)** | `cd frontend; flutter test test/scrum_259_voucher_source_test.dart` | **19/19 PASS** | `All tests passed!` · `flutter analyze` đạt 0 lỗi / 0 cảnh báo |
| **Hồi quy toàn bộ Backend** *(sau mở khóa tạm `1L/0L` trong file test)* | `cd backend; .\mvnw.cmd test` | **621/621 PASS** | `BUILD SUCCESS` (không sửa mã nguồn production) |
| **Hồi quy toàn bộ Frontend** | `cd frontend; flutter test` | **374/374 PASS** | `All tests passed!` |

> **Minh bạch kỹ thuật:** Tester giữ nguyên 100% mã nguồn production (`backend/src/main/**`, `frontend/lib/**`, `database/**`). Trên nhánh `test/SCRUM-259-e6-2-voucher`, chỉ sửa 2 literal test (`1 -> 1L`, `0 -> 0L`) trong `SurveyRewardIssuerTest.java` để Maven biên dịch chạy được bộ test automation và hồi quy, đồng thời lưu nguyên log lỗi biên dịch gốc tại [evidence/TC-01_FAIL.txt](evidence/TC-01_FAIL.txt) và báo cáo `BUG-SCRUM259-01`.

---

## 4. Kết quả theo nhóm kiểm thử (`Mã nguồn — qa-wb`)

1. **Độ phủ nhánh & Unit Test (`TC-01` — FAIL):** Unit test backend `SurveyRewardIssuerTest.java` bị lỗi biên dịch trên `dev` do commit `064d9a8`; unit test frontend `m2_02_voucher_screen_test.dart` mới có 2 case, bỏ sót nhiều nhánh xử lý biên.
2. **Phân quyền cơ sở/chi nhánh & RLS (`TC-02` PASS, `TC-03` FAIL):** RPC `issue_survey_reward` khóa chặt `service_role` + cô lập `business_id`; API `/rewards` và `/voucher-redemptions` chặn 401 khi không JWT và RPC `redeem_voucher` kiểm tra chặt `has_business_role` + `has_branch_access`. Tuy nhiên, `GET /api/v1/surveys/session/{id}` mở công khai lộ `client_ip`/`user_agent`/`customer_id`, repo `database/` thiếu DDL/RLS cho `public.vouchers` và chưa ghi `branch_id` phát hành.
3. **Validation đầu vào, mã lỗi HTTP & ngoại lệ (`TC-04` FAIL, `TC-05` FAIL, `TC-14` FAIL):** `SurveyRewardIssuer.toDto()` ném `NullPointerException` nếu `value == null`; `SurveyServiceImpl.submitRating()` không bắt lỗi từ `award(session)` làm sập cả API rate; `M202VoucherScreen` chưa chặn mã rỗng/hết hạn và `RewardOffer.fromJson` thiếu null-safety gây rơi về `local-...` fallback.
4. **An toàn bí mật & Coding Conventions (`TC-06` PASS, `TC-07` PASS):** Không phát hiện lộ `SUPABASE_SERVICE_ROLE_KEY`, token hay mật khẩu cứng trong diff/code/log; cấu trúc thư mục và đặt tên tuân thủ quy ước.
5. **Logic hiển thị M2-02, lưu voucher & ghi bảng `vouchers` (`TC-08`, `TC-09`, `TC-10`, `TC-12` PASS; `TC-11`, `TC-13` FAIL):** Hiển thị QR/4 loại quà, đếm ngược, hủy `Timer`, copy clipboard, điều hướng từ M1-02/M1-04/M1-06, sinh mã 10 ký tự và retry `23505` hoạt động tốt. Tuy nhiên, M2-02 thiếu tính năng **Lưu voucher** & không khôi phục được khi F5 (`TC-11`), và nhánh idempotency `IF FOUND` trong SQL trả sai `expiresAt` / bỏ qua `status` (`TC-13`).

---

## 5. Danh sách Bug phát hiện (Chi tiết mẫu Jira tại [bug_reports.md](bug_reports.md))

| Mã theo dõi | Summary chuẩn Jira (Mục 9.2) | Mức độ / Priority Jira | Trạng thái | TC liên kết |
| :--- | :--- | :---: | :---: | :---: |
| **BUG-SCRUM259-01** | `[E6.2][SurveyRewardIssuer] Lỗi biên dịch SurveyRewardIssuerTest trên dev và NullPointerException trong toDto() khi value null` | Critical / **Highest** | Confirmed (Chờ tạo Jira) | `TC-01`, `TC-04` |
| **BUG-SCRUM259-02** | `[E6.2][SurveyServiceImpl] Lỗi phát hành voucher làm sập toàn bộ API POST /api/v1/surveys/rate dù đã lưu đánh giá` | High / **High** | Confirmed (Chờ tạo Jira) | `TC-05` |
| **BUG-SCRUM259-03** | `[E6.2][SQL/vouchers] Nhánh idempotency issue_survey_reward trả sai expiresAt và bỏ qua trạng thái USED/EXPIRED` | High / **High** | Confirmed (Chờ tạo Jira) | `TC-13` |
| **BUG-SCRUM259-04** | `[E6.2][M2-02] Thiếu chức năng lưu ảnh/lưu voucher và mất trắng voucher khi tải lại trang` | High / **High** | Confirmed (Chờ tạo Jira) | `TC-11` |
| **BUG-SCRUM259-05** | `[E6.2][M2-02/RewardOffer] Thiếu xử lý biên mã rỗng/hết hạn/ngày sai và TypeError trong RewardOffer.fromJson` | Medium / **Medium** | Confirmed (Chờ tạo Jira) | `TC-14` |
| **BUG-SCRUM259-06** | `[E6.2][Security/DB] Endpoint GET /api/v1/surveys/session/{id} mở công khai lộ thông tin nội bộ và thiếu script RLS bảng vouchers` | Medium / **Medium** | Confirmed (Chờ tạo Jira) | `TC-03` |

---

## 6. Liên kết Scripts & Bằng chứng

- **Test cases:** [test_cases.md](test_cases.md)
- **Bug reports (mẫu tạo Jira mục 9.3):** [bug_reports.md](bug_reports.md)
- **Postman collection & environment:** [postman/scrum_259_e6_2_voucher.postman_collection.json](postman/scrum_259_e6_2_voucher.postman_collection.json) · [postman/cx_shield_dev.postman_environment.json](postman/cx_shield_dev.postman_environment.json)
- **Thư mục bằng chứng (`TC-01` → `TC-14`):** [evidence/](evidence/)
- **Automation scripts:**
  - [VoucherE62SourceTest.java](../../backend/src/test/java/com/cxshield/backend/reward/VoucherE62SourceTest.java)
  - [VoucherE62SecurityTest.java](../../backend/src/test/java/com/cxshield/backend/reward/VoucherE62SecurityTest.java)
  - [scrum_259_voucher_source_test.dart](../../frontend/test/scrum_259_voucher_source_test.dart)

---

## 7. Kết luận (Đối chiếu điều kiện kết thúc — Test Plan Mục 10.2)

- **Trạng thái nghiệm thu Story `SCRUM-138` (E6.2):** **CHƯA ĐẠT điều kiện kết thúc (Mục 10.2)** do còn **1 bug Critical (`Highest`)** và **3 bug High (`High`)** đang mở.
- **Hành động tiếp theo:** Tạo các Bug ticket trên Jira gán cho người code (`cuongpipe`), ưu tiên sửa ngay `BUG-SCRUM259-01` (gãy build test backend trên `dev`) và các bug High; sau khi Dev chuyển sang `In Review`, QA chạy kiểm thử lại (Retest) kèm bằng chứng PASS mới trước khi đóng story.
