# Test Scripts (Automation) — SCRUM-259: [E6.2] Kiểm thử mã nguồn màn nhận và lưu voucher

- **Jira Ticket:** `SCRUM-259` (Story cha: `SCRUM-138` · Task code: `SCRUM-258`)
- **Nhánh chứa scripts:** `test/SCRUM-259-e6-2-voucher` (tách từ `origin/dev` tại commit `41c0795`)
- **Người thực hiện:** Dong Gun Lê Ngô

---

## 1. Điều kiện môi trường chạy

- **Backend:** Java 21+ (đã xác minh chạy thực tế trên JDK 25 / release 21), Spring Boot 4.0.0, Maven Wrapper (`backend/mvnw.cmd`).
- **Frontend:** Flutter SDK (`flutter test`).
- **Tính độc lập & An toàn:** Toàn bộ automation test sử dụng Mock (`Mockito`, `MockClient`, `MockMvc` + `SecurityMockMvcRequestPostProcessors.jwt`) và kiểm tra trực tiếp file migration SQL trong `database/`; **không** kết nối Supabase production, **không** dùng secret hay dữ liệu thật.

---

## 2. Danh mục tệp Automation Test Scripts

### Tệp mới bổ sung cho `SCRUM-259` (33 automated tests)

| STT | Tệp Automation | Loại kiểm thử | Số test | Test Cases bao phủ |
| :---: | :--- | :--- | :---: | :--- |
| 1 | [VoucherE62SourceTest.java](../../backend/src/test/java/com/cxshield/backend/reward/VoucherE62SourceTest.java) | Backend Unit + White-box SQL Verification (JUnit 5 + Mockito) | **11** | `SRC-259-06`, `07`, `08`, `09`, `10`, `12B`, `13`, `14`, `15` |
| 2 | [VoucherE62SecurityTest.java](../../backend/src/test/java/com/cxshield/backend/reward/VoucherE62SecurityTest.java) | Backend Security & Access Control (Spring MockMvc + JWT) | **3** | `SRC-259-11`, `12A` |
| 3 | [scrum_259_voucher_source_test.dart](../../frontend/test/scrum_259_voucher_source_test.dart) | Frontend Widget & Unit White-box (Flutter Test) | **19** | `SRC-259-01`, `02`, `03`, `04`, `05`, `16`, `17`, `18`, `19` |

### Tệp Unit Test sẵn có của task code (Hồi quy liên quan)

- [m2_02_voucher_screen_test.dart](../../frontend/test/m2_02_voucher_screen_test.dart) — 2 tests (`SCRUM-258`)
- [m1_04_feedback_screen_test.dart](../../frontend/test/m1_04_feedback_screen_test.dart) — 8 tests (`E1.3`, `E1.4`, `E6.2`, `E19.3`)
- [m1_02_google_review_screen_test.dart](../../frontend/test/m1_02_google_review_screen_test.dart) — 4 tests (`E1.2`)
- [SurveyRewardIssuerTest.java](../../backend/src/test/java/com/cxshield/backend/reward/SurveyRewardIssuerTest.java) — 2 tests *(Lưu ý: trên `origin/dev@41c0795` bị lỗi biên dịch `BUG-SCRUM259-01`; trên nhánh test này đã sửa tạm 2 literal test `1 -> 1L`, `0 -> 0L` để mở khóa biên dịch chạy toàn bộ bộ test backend)*
- [RewardServiceTest.java](../../backend/src/test/java/com/cxshield/backend/reward/RewardServiceTest.java) — 5 tests
- [VoucherRedemptionServiceTest.java](../../backend/src/test/java/com/cxshield/backend/reward/VoucherRedemptionServiceTest.java) — 7 tests
- [SurveyControllerTest.java](../../backend/src/test/java/com/cxshield/backend/SurveyControllerTest.java) — 12 tests

---

## 3. Lệnh chạy kiểm thử (Windows PowerShell)

### 3.1. Chạy riêng bộ kiểm thử mã nguồn SCRUM-259 (Mới bổ sung)

```powershell
# Backend (14 tests: VoucherE62SourceTest + VoucherE62SecurityTest)
cd backend
.\mvnw.cmd test "-Dtest=VoucherE62SourceTest,VoucherE62SecurityTest"

# Frontend (19 tests: scrum_259_voucher_source_test.dart)
cd ..\frontend
flutter test test/scrum_259_voucher_source_test.dart
```

### 3.2. Chạy bộ kiểm thử mục tiêu toàn luồng Voucher & Khảo sát (E6.1 / E6.2 / E6.3)

```powershell
# Backend (40 tests)
cd backend
.\mvnw.cmd test "-Dtest=VoucherE62SourceTest,VoucherE62SecurityTest,SurveyRewardIssuerTest,RewardServiceTest,SurveyControllerTest,VoucherRedemptionServiceTest"

# Frontend (33 tests)
cd ..\frontend
flutter test test/scrum_259_voucher_source_test.dart test/m2_02_voucher_screen_test.dart test/m1_04_feedback_screen_test.dart test/m1_02_google_review_screen_test.dart
```

### 3.3. Chạy kiểm thử hồi quy toàn dự án (Full Regression)

```powershell
# Toàn bộ Backend (621 tests)
cd backend
.\mvnw.cmd test

# Toàn bộ Frontend (374 tests)
cd ..\frontend
flutter test
```

---

## 4. Nguyên tắc xác minh lỗi trong Automation Script

Đối với các kịch bản kiểm thử phát hiện lỗi (`FAIL` trong [test-cases.md](test-cases.md)), các hàm test tương ứng được thiết kế để **tái hiện và khẳng định chính xác hành vi lỗi hiện tại trong mã nguồn** (ví dụ `assertThrows(NullPointerException.class, ...)`, `throwsA(isA<TypeError>())`, khẳng định HTTP 200 không JWT trên `/api/v1/surveys/session/{id}`, khẳng định thiếu nút Lưu/route trên M2-02). Cách thiết kế này giúp:
1. Đảm bảo bộ test runner luôn chạy trọn vẹn (`BUILD SUCCESS` / `All tests passed!`) làm bằng chứng tự động không thể chối cãi cho từng bug trong [bug-reports.md](bug-reports.md).
2. Khi Dev sửa từng bug xong, các assertion tái hiện bug sẽ lập tức báo đỏ để QA cập nhật sang assertion kỳ vọng sau sửa lỗi và chạy kiểm thử hồi quy (Retest).
