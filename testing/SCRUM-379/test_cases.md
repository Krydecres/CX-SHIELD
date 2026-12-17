# Test Cases — SCRUM-379: [E25.1] Kiểm thử tự động link giới thiệu sau khảo sát

- **Mã task Jira:** `SCRUM-379` (`qa-auto`, `Sau-MVP`)
- **Story cha:** `SCRUM-180` (`[E25.1] Link giới thiệu sau khảo sát`)
- **Task code kiểm thử:** `SCRUM-281` (`origin/dev@70bcfeb`)
- **Nhánh kiểm thử:** `test/SCRUM-379-e25-1-referral-auto`
- **Người thực hiện:** Dong Gun Lê Ngô
- **Ngày thực hiện:** `09/12/2026`
- **Test scripts automation:**
  - Backend: `backend/src/test/java/com/cxshield/backend/service/impl/ReferralE251AutomationTest.java`
  - Frontend: `frontend/test/scrum_379_referral_automation_test.dart`

---

## Bảng Test Cases Automation, Smoke & Regression (6 TC: 5 PASS | 1 FAIL | 0 BLOCKED)

| ID | Nhóm | Tên test case | Điều kiện đầu vào | Các bước tự động | Kết quả mong đợi | Kết quả thực tế | Trạng thái | Bằng chứng | Bug ID |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- | :---: | :--- | :--- |
| `TC-01` | Smoke (Backend) | Smoke `POST /api/v1/surveys/{sessionId}/referral` sinh và trả link giới thiệu hợp lệ | `MockMvc` với `ReferralService` | 1. Gọi `POST /api/v1/surveys/{sessionId}/referral`. | HTTP `200 OK`, `data.referralCode = REFAUTO234`, `data.referralUrl = https://app.cxshield.vn/s/MC-B04?ref=REFAUTO234`. | PASS (`smokeCreateOrFetchReferralLink`). | `PASS` | `evidence/TC-01_TC-02_backend_auto.txt` | — |
| `TC-02` | Negative Auto (Backend) | Automation kiểm tra phản hồi khi không tìm thấy phiên và khi phiên khảo sát chưa hoàn thành | `MockMvc` với `ReferralService` | 1. Gọi khi không tìm thấy phiên → `400`.<br>2. Gọi khi phiên chưa hoàn thành (`IllegalStateException`) → kỳ vọng `409/400`. | Cả 2 trường hợp trả mã lỗi 4xx rõ ràng. | FAIL ở nhánh 2: `IllegalStateException` không được `GlobalExceptionHandler` ánh xạ nên trả HTTP `500 Internal Server Error` thay vì `409/400`. | `FAIL` | `evidence/TC-01_TC-02_backend_auto.txt` | `SCRUM-576` |
| `TC-03` | Smoke (Frontend) | Luồng tự động M2-03: Hiển thị link giới thiệu và sao chép vào clipboard kèm snackbar | `M203ReferralScreen` với `_FakeReferralApi` | 1. Render `M203ReferralScreen`.<br>2. Bấm nút `Sao chép`. | Ghi đúng URL vào clipboard và hiện snackbar `Đã sao chép link giới thiệu!`. | PASS (`TC-03`). | `PASS` | `evidence/TC-03_TC-04_frontend_auto.txt` | — |
| `TC-04` | Negative Auto (Frontend) | Luồng tự động M2-03: Hiển thị thông báo lỗi và khôi phục thành công khi bấm `Thử lại` | `M203ReferralScreen` với `_FakeReferralApi(failOnce = true)` | 1. Lần tải đầu báo lỗi → bấm `Thử lại` → tải thành công. | Gọi lại API lần 2 (`calls == 2`) và hiển thị link giới thiệu. | PASS (`TC-04`). | `PASS` | `evidence/TC-03_TC-04_frontend_auto.txt` | — |
| `TC-05` | Regression (Backend) | Chạy toàn bộ bộ kiểm thử hồi quy Backend (`mvnw test`) | Nhánh `test/SCRUM-379-e25-1-referral-auto` *(mở khóa tạm 2 literal `1L`/`0L` trong `SurveyRewardIssuerTest.java` do lỗi `SCRUM-546` trên `dev`)* | 1. Chạy `.\mvnw.cmd test`. | 100% test hồi quy Backend PASS (`BUILD SUCCESS`). | PASS: **609/609 tests PASS** (`BUILD SUCCESS` trong `56.9s`). | `PASS` | `evidence/TC-05_backend_regression.txt` | `SCRUM-546` *(đã mở)* |
| `TC-06` | Regression (Frontend) | Chạy toàn bộ bộ kiểm thử hồi quy Frontend (`flutter test`) | Nhánh `test/SCRUM-379-e25-1-referral-auto` | 1. Chạy `flutter test`. | 100% test hồi quy Frontend PASS (`All tests passed!`). | PASS: **357/357 tests PASS** (`All tests passed!` trong `01:18`). | `PASS` | `evidence/TC-06_frontend_regression.txt` | — |
