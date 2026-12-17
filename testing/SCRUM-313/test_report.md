# Test Report — SCRUM-313: [E6.2] Kiểm thử tự động màn nhận và lưu voucher

- **Mã task Jira:** `SCRUM-313` (`qa-auto`, `Sau-MVP`)
- **Story cha:** `SCRUM-138` (`[E6.2] Màn hình Nhận & Lưu voucher`)
- **Task code kiểm thử:** `SCRUM-258` (`origin/dev@70bcfeb`)
- **Nhánh kiểm thử:** `test/SCRUM-313-e6-2-voucher-auto`
- **Người thực hiện:** Dong Gun Lê Ngô
- **Ngày lập báo cáo:** `09/12/2026`
- **Quy chuẩn áp dụng:** Test Plan CX-SHIELD v2.0 (07/12/2026)

---

## 1. Mục tiêu và phạm vi kiểm thử tự động

Xây dựng và thực thi bộ kiểm thử tự động (`qa-auto`), smoke test và kiểm thử hồi quy cho luồng chính **M2-02: Nhận & Lưu voucher (E6.2)**:
- Xác minh cả khách đánh giá cao (5 sao — `M1-02`) và khách đánh giá thấp (2 sao — `M1-04`/`M1-06`) đều nhận được ưu đãi cảm ơn như nhau ngay sau khảo sát mà không bị ép đăng đánh giá Google Maps.
- Xác minh hiển thị mã QR (`QrImageView`), mã voucher 10 ký tự, nút sao chép mã vào clipboard, đồng hồ đếm ngược thời hạn theo giây và trạng thái hết hạn, cũng như xử lý an toàn khi thiếu/sai định dạng `expiresAt`.

---

## 2. Bộ Test Scripts Automation đã xây dựng

1. **Backend Automation (Spring Boot + MockMvc + JUnit 5):**
   - `backend/src/test/java/com/cxshield/backend/voucher/VoucherE62AutomationTest.java` (4 test methods phủ `TC-01` đến `TC-04`)
2. **Frontend Automation (Flutter Widget E2E):**
   - `frontend/test/scrum_313_voucher_automation_test.dart` (4 test widget E2E phủ `TC-05` đến `TC-08`)

---

## 3. Bảng tổng hợp kết quả thực thi

### 3.1. Tổng hợp Test Cases (`test_cases.md`)

| Chỉ số | Số lượng | Tỷ lệ |
| :--- | :---: | :---: |
| **Tổng số Test Case** | **10** | **100%** |
| **PASS** | **10** | **100%** |
| **FAIL** | **0** | **0%** |
| **BLOCKED** | **0** | **0%** |
| **Bug phát hiện mới** | **0** *(tái hiện lỗi biên dịch có sẵn `SCRUM-546` trên `dev`)* | — |

### 3.2. Kết quả chạy lệnh thực tế (Bằng chứng trong `testing/SCRUM-313/evidence/`)

| Hạng mục | Lệnh thực thi | Kết quả thực tế | File bằng chứng |
| :--- | :--- | :---: | :--- |
| **Backend Automation (`TC-01..04`)** | `cd backend; .\mvnw.cmd test "-Dtest=VoucherE62AutomationTest"` | **4/4 PASS** (`BUILD SUCCESS`, 32.6s) | `evidence/TC-01_to_TC-04_backend_auto.txt` |
| **Backend Regression (`TC-09`)** | `cd backend; .\mvnw.cmd test` | **611/611 PASS** (`BUILD SUCCESS`, 1m00s) | `evidence/TC-09_backend_regression.txt` |
| **Frontend Automation (`TC-05..08`)** | `cd frontend; flutter test test/scrum_313_voucher_automation_test.dart --reporter expanded` | **4/4 PASS** (`All tests passed!`, 1s) | `evidence/TC-05_to_TC-08_frontend_auto.txt` |
| **Frontend Regression (`TC-10`)** | `cd frontend; flutter test` | **359/359 PASS** (`All tests passed!`, 1m09s) | `evidence/TC-10_frontend_regression.txt` |

---

## 4. Ghi nhận về Bug liên quan đã tồn tại (không tạo trùng)

- **`SCRUM-546` (`Highest`)**: Lỗi biên dịch `SurveyRewardIssuerTest.java:34,52` trên `origin/dev@70bcfeb` (`int cannot be converted to java.lang.Long`). Để chạy được bộ automation và hồi quy 611 tests trên nhánh test này, Tester chỉ mở khóa tối thiểu 2 literal `1L`/`0L` trong file test, **không sửa mã nguồn production**.

---

## 5. Kết luận

- Toàn bộ **10/10 test case automation, smoke và hồi quy** của **`SCRUM-313`** đã đạt **PASS** (**611/611** Backend + **359/359** Frontend).
- Chuyển **`SCRUM-313`** sang **`In Review`** và đính kèm đầy đủ link Test cases, Test scripts, Test report và Bằng chứng trên Jira theo đúng Test Plan CX-SHIELD v2.0.
