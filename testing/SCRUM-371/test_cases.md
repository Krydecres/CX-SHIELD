# Test Cases — SCRUM-371: [E19.3] Kiểm thử mã nguồn tích hợp reCAPTCHA v3

- **Mã task Jira:** `SCRUM-371` (`qa-wb`, `Sau-MVP`)
- **Story cha:** `SCRUM-168` (`[E19.3] Tích hợp reCAPTCHA v3`)
- **Task code kiểm thử:** `SCRUM-279` (`origin/dev@70bcfeb`)
- **Nhánh kiểm thử:** `test/SCRUM-371-e19-3-recaptcha`
- **Người thực hiện:** Dong Gun Lê Ngô
- **Ngày thực hiện:** `09/12/2026`
- **Test scripts:**
  - Backend: `backend/src/test/java/com/cxshield/backend/service/RecaptchaE193SourceTest.java` (cùng `RecaptchaServiceTest.java`)

---

## Bảng Test Cases Kiểm thử mã nguồn (8 TC: 8 PASS | 0 FAIL | 0 BLOCKED)

| ID | Nhóm | Tên test case | Điều kiện đầu vào | Các bước | Kết quả mong đợi | Kết quả thực tế | Trạng thái | Bằng chứng | Bug ID |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- | :---: | :--- | :--- |
| `TC-01` | Boundary & Logic | Giá trị biên `score == minScore` (`0.50`) và `hostname` không phân biệt hoa thường | `RecaptchaService` với `minScore=0.5`, `allowedHostnames=["app.cxshield.vn"]` | 1. Mock Google Siteverify trả `score=0.5`, `hostname="APP.CXSHIELD.VN"`.<br>2. Gọi `verify()`. | Trả `Optional.of(0.50)`. | PASS (`acceptsExactBoundaryScoreAndCaseInsensitiveHostname`). | `PASS` | `evidence/TC-01_to_TC-08_backend_wb.txt` | — |
| `TC-02` | Negative (Null Score) | Từ chối khi Google trả `score = null` dù `success = true` | `RecaptchaService` | 1. Mock Siteverify trả `success=true, score=null`. | Ném `IllegalArgumentException`. | PASS (`rejectsNullScoreEvenWhenSuccessTrue`). | `PASS` | `evidence/TC-01_to_TC-08_backend_wb.txt` | — |
| `TC-03` | Persistence (`survey_sessions`) | `FeedbackServiceImpl` lưu `recaptcha_score` vào `survey_sessions` sau khi xác minh thành công | `FeedbackServiceImpl` với `RecaptchaService` mock trả `0.92` | 1. Gọi `submitFeedback(dto)` kèm `recaptchaToken`.<br>2. Kiểm tra `session.getRecaptchaScore()` và `sessionRepo.save()`. | `session.getRecaptchaScore() == 0.92` và gọi `sessionRepo.save()`. | PASS (`persistsRecaptchaScoreIntoSurveySession`). | `PASS` | `evidence/TC-01_to_TC-08_backend_wb.txt` | — |
| `TC-04` | Negative (Config) | Từ chối (`IllegalStateException`) khi bật reCAPTCHA nhưng thiếu `RECAPTCHA_SECRET_KEY` hoặc `RECAPTCHA_ALLOWED_HOSTNAMES` | `RecaptchaServiceTest` | 1. Gọi `verify()` khi thiếu secret / allowedHostnames. | Ném `IllegalStateException`, không gửi request ra ngoài. | PASS (`RecaptchaServiceTest`). | `PASS` | `evidence/TC-01_to_TC-08_backend_wb.txt` | — |
| `TC-05` | Negative (Input) | Từ chối (`IllegalArgumentException`) khi token rỗng, `success=false`, sai `action`, sai `hostname` hoặc `score < minScore` | `RecaptchaServiceTest` | 1. Chạy 5 nhánh lỗi đầu vào & phản hồi Google. | Tất cả đều bị từ chối với `IllegalArgumentException`. | PASS (`RecaptchaServiceTest`). | `PASS` | `evidence/TC-01_to_TC-08_backend_wb.txt` | — |
| `TC-06` | Error Handling | Xử lý lỗi mạng / timeout (`RestClientException`, connect 3s / read 5s) | `RecaptchaServiceTest` | 1. Mock `ResourceAccessException` / 500 từ Google Siteverify. | Chuyển đổi sang `IllegalArgumentException` thân thiện, không lộ stacktrace/secret. | PASS (`RecaptchaServiceTest`). | `PASS` | `evidence/TC-01_to_TC-08_backend_wb.txt` | — |
| `TC-07` | Security | Xác minh không hardcode `RECAPTCHA_SECRET_KEY` trong mã nguồn và bỏ qua sạch khi `RECAPTCHA_ENABLED=false` | `RecaptchaService.java` | 1. Rà soát mã nguồn và chạy test disabled mode. | Không hardcode secret; trả `Optional.empty()` khi tắt. | PASS (`RecaptchaServiceTest`). | `PASS` | `evidence/TC-01_to_TC-08_backend_wb.txt` | — |
| `TC-08` | Unit Test Coverage | Kiểm tra toàn bộ suite unit test reCAPTCHA (`RecaptchaServiceTest` + `RecaptchaE193SourceTest`) | Nhánh `test/SCRUM-371-e19-3-recaptcha` | 1. Chạy `.\mvnw.cmd test "-Dtest=RecaptchaE193SourceTest,RecaptchaServiceTest"`. | 100% PASS (`BUILD SUCCESS`). | PASS: **13/13 PASS** (`RecaptchaServiceTest` 10/10 + `RecaptchaE193SourceTest` 3/3). | `PASS` | `evidence/TC-01_to_TC-08_backend_wb.txt` | — |
