# Test Cases — SCRUM-373: [E19.3] Kiểm thử tự động tích hợp reCAPTCHA v3

- **Mã task Jira:** `SCRUM-373` (`qa-auto`, `Sau-MVP`)
- **Story cha:** `SCRUM-168` (`[E19.3] Tích hợp reCAPTCHA v3`)
- **Task code kiểm thử:** `SCRUM-279` (`origin/dev@70bcfeb`)
- **Nhánh kiểm thử:** `test/SCRUM-373-e19-3-recaptcha-auto`
- **Người thực hiện:** Dong Gun Lê Ngô
- **Ngày thực hiện:** `09/12/2026`
- **Test scripts automation:**
  - Backend: `backend/src/test/java/com/cxshield/backend/service/RecaptchaE193AutomationTest.java`
  - Frontend: `frontend/test/scrum_373_recaptcha_automation_test.dart`

---

## Bảng Test Cases Automation, Smoke & Regression (5 TC: 5 PASS | 0 FAIL | 0 BLOCKED)

| ID | Nhóm | Tên test case | Điều kiện đầu vào | Các bước tự động | Kết quả mong đợi | Kết quả thực tế | Trạng thái | Bằng chứng | Bug ID |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- | :---: | :--- | :--- |
| `TC-01` | Smoke (Backend) | Smoke `POST /api/v1/feedbacks` kèm `recaptchaToken` hợp lệ trả `200 OK` | `MockMvc` với `FeedbackService` | 1. Gửi `POST /api/v1/feedbacks` kèm `recaptchaToken="valid-v3-token"`. | HTTP `200 OK`, `data.targetScreen = M1-06`. | PASS (`smokeSubmitFeedbackWithValidRecaptchaToken`). | `PASS` | `evidence/TC-01_TC-02_backend_auto.txt` | — |
| `TC-02` | Negative Auto (Backend) | Automation chặn bot khi xác minh reCAPTCHA thất bại / điểm thấp bằng HTTP `400` | `MockMvc` với `FeedbackService` ném `IllegalArgumentException` | 1. Gửi `POST /api/v1/feedbacks` với token bot điểm thấp. | HTTP `400 Bad Request`. | PASS (`blocksBotWhenRecaptchaVerificationFails` + `RecaptchaServiceTest` 10/10). | `PASS` | `evidence/TC-01_TC-02_backend_auto.txt` | — |
| `TC-03` | Automation (Frontend) | Automation `SurveyApiService.submitFeedback` gửi kèm `recaptchaToken` khi có và bỏ qua khi `null` | `SurveyApiService` với `MockClient` | 1. Gọi có token → body có `recaptchaToken`.<br>2. Gọi không token → body không có key `recaptchaToken`. | Truyền đúng payload cho cả 2 nhánh. | PASS (`TC-03`). | `PASS` | `evidence/TC-03_frontend_auto.txt` | — |
| `TC-04` | Regression (Backend) | Chạy toàn bộ bộ kiểm thử hồi quy Backend (`mvnw test`) | Nhánh `test/SCRUM-373-e19-3-recaptcha-auto` *(mở khóa tạm 2 literal `1L`/`0L` trong `SurveyRewardIssuerTest.java` do lỗi `SCRUM-546` trên `dev`)* | 1. Chạy `.\mvnw.cmd test`. | 100% test hồi quy Backend PASS (`BUILD SUCCESS`). | PASS: **609/609 tests PASS** (`BUILD SUCCESS` trong `01:05 min`). | `PASS` | `evidence/TC-04_backend_regression.txt` | `SCRUM-546` *(đã mở)* |
| `TC-05` | Regression (Frontend) | Chạy toàn bộ bộ kiểm thử hồi quy Frontend (`flutter test`) | Nhánh `test/SCRUM-373-e19-3-recaptcha-auto` | 1. Chạy `flutter test`. | 100% test hồi quy Frontend PASS (`All tests passed!`). | PASS: **356/356 tests PASS** (`All tests passed!` trong `01:18`). | `PASS` | `evidence/TC-05_frontend_regression.txt` | — |
