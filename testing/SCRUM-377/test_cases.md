# Test Cases — SCRUM-377: [E25.1] Kiểm thử mã nguồn link giới thiệu sau khảo sát

- **Mã task Jira:** `SCRUM-377` (`qa-wb`, `Sau-MVP`)
- **Story cha:** `SCRUM-180` (`[E25.1] Link giới thiệu sau khảo sát`)
- **Task code kiểm thử:** `SCRUM-281` (`origin/dev@70bcfeb`)
- **Nhánh kiểm thử:** `test/SCRUM-377-e25-1-referral`
- **Người thực hiện:** Dong Gun Lê Ngô
- **Ngày thực hiện:** `09/12/2026`
- **Test scripts:**
  - Backend: `backend/src/test/java/com/cxshield/backend/service/impl/ReferralE251SourceTest.java` (cùng `ReferralServiceImplTest.java`)
  - Frontend (sẵn có): `frontend/test/m2_03_referral_screen_test.dart`

---

## Bảng Test Cases Kiểm thử mã nguồn (8 TC: 7 PASS | 1 FAIL | 0 BLOCKED)

| ID | Nhóm | Tên test case | Điều kiện đầu vào | Các bước | Kết quả mong đợi | Kết quả thực tế | Trạng thái | Bằng chứng | Bug ID |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- | :---: | :--- | :--- |
| `TC-01` | Concurrency & URL | Xử lý race-condition khi 2 request song song insert cùng `sessionId` và chuẩn hóa `frontendUrl` bỏ dấu `/` thừa | `ReferralServiceImpl` với `frontendUrl = "https://app.cxshield.vn///"` | 1. Mock `save()` ném `duplicate key`, lần đọc thứ 2 trả bản ghi đã tồn tại.<br>2. Kiểm tra URL trả về. | Trả bản ghi đã tồn tại với URL `https://app.cxshield.vn/s/MC-B04?ref=REFCONC234`. | PASS (`handlesConcurrentInsertRaceConditionSafely`). | `PASS` | `evidence/TC-01_to_TC-05_backend_wb.txt` | — |
| `TC-02` | Input Validation | Chặn `sessionId == null` và phiên khảo sát chưa ở trạng thái `COMPLETED` | `ReferralServiceImpl` | 1. Gọi với `null` → `IllegalArgumentException`.<br>2. Gọi với `status = IN_PROGRESS` → `IllegalStateException`. | Cả 2 trường hợp bị chặn trước khi ghi vào `referrals`. | PASS (`rejectsNullSessionAndIncompleteSession`). | `PASS` | `evidence/TC-01_to_TC-05_backend_wb.txt` | — |
| `TC-03` | Logic & Idempotency | Sinh mã giới thiệu 10 ký tự bằng `SecureRandom` và trả lại cùng mã khi gọi lại trên cùng phiên | `ReferralServiceImplTest` | 1. Chạy các test idempotency và sinh mã duy nhất. | Mã hợp lệ, không sinh trùng trong bảng `referrals`. | PASS (`ReferralServiceImplTest` 7/7). | `PASS` | `evidence/TC-01_to_TC-05_backend_wb.txt` | — |
| `TC-04` | Error Handling | Chặn phiên không có `qrCode` hợp lệ hoặc cạn số lần thử sinh mã duy nhất | `ReferralServiceImplTest` | 1. Chạy các nhánh ngoại lệ trong `ReferralServiceImplTest`. | Ném `IllegalStateException` rõ ràng. | PASS (`ReferralServiceImplTest`). | `PASS` | `evidence/TC-01_to_TC-05_backend_wb.txt` | — |
| `TC-05` | Unit Test Coverage (BE) | Chạy toàn bộ suite Backend E25.1 (`ReferralE251SourceTest` + `ReferralServiceImplTest`) | Nhánh `test/SCRUM-377-e25-1-referral` | 1. Chạy `.\mvnw.cmd test "-Dtest=ReferralE251SourceTest,ReferralServiceImplTest"`. | 100% PASS (`BUILD SUCCESS`). | PASS: **9/9 PASS** (`ReferralServiceImplTest` 7/7 + `ReferralE251SourceTest` 2/2). | `PASS` | `evidence/TC-01_to_TC-05_backend_wb.txt` | — |
| `TC-06` | Frontend UI & Copy | Chạy widget test `m2_03_referral_screen_test.dart` kiểm tra hiển thị link giới thiệu và sao chép clipboard | `frontend/test/m2_03_referral_screen_test.dart` | 1. Chạy `flutter test test/m2_03_referral_screen_test.dart`. | Toàn bộ test PASS. | PASS: **4/4 PASS** *(ghi nhận cảnh báo `tap()` ngoài khung nhìn ở dòng 174)*. | `PASS` | `evidence/TC-06_to_TC-08_frontend_wb.txt` | — |
| `TC-07` | Security | Rà soát không hardcode secret/token trong `ReferralServiceImpl.java` và `m2_03_referral_screen.dart` | `origin/dev@70bcfeb` | 1. Rà soát mã nguồn E25.1. | 0 secret hardcode, dùng `SecureRandom` an toàn. | PASS. | `PASS` | `evidence/TC-01_to_TC-05_backend_wb.txt` | — |
| `TC-08` | Coding Conventions | Chạy `flutter analyze` trên `m2_03_referral_screen.dart` và `m2_03_referral_screen_test.dart` | Nhánh `test/SCRUM-377-e25-1-referral` | 1. Chạy `flutter analyze`. | 0 lỗi và 0 cảnh báo. | FAIL: `flutter analyze` báo **10 cảnh báo `avoid_relative_lib_imports`** tại `test/m2_03_referral_screen_test.dart:6-15` (cùng cảnh báo hit-test `tap()` dòng 174). | `FAIL` | `evidence/TC-06_to_TC-08_frontend_wb.txt` | `SCRUM-575` |
