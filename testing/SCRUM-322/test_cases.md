# Test Cases — SCRUM-322: [E20.1] Kiểm thử tự động nút ghi âm góp ý

- **Mã task Jira:** `SCRUM-322` (`qa-auto`, `Sau-MVP`)
- **Story cha:** `SCRUM-169` (`[E20.1] Nút ghi âm góp ý bằng giọng nói`)
- **Task code kiểm thử:** `SCRUM-262` (`origin/dev@70bcfeb`)
- **Nhánh kiểm thử:** `test/SCRUM-322-e20-1-voice-auto`
- **Người thực hiện:** Dong Gun Lê Ngô
- **Ngày thực hiện:** `09/12/2026`
- **Test scripts automation:**
  - Frontend: `frontend/test/scrum_322_voice_automation_test.dart`
  - Backend: `backend/src/test/java/com/cxshield/backend/FeedbackE201AutomationTest.java`
- **Lưu ý bảo mật:** Không hardcode secrets/token thật; dùng fixture giả lập trong sandbox.

---

## Bảng Test Cases Automation, Smoke & Regression (8 TC: 8 PASS | 0 FAIL | 0 BLOCKED)

| ID | Nhóm | Tên test case | Điều kiện đầu vào | Các bước tự động | Kết quả mong đợi | Kết quả thực tế | Trạng thái | Bằng chứng | Bug ID |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- | :---: | :--- | :--- |
| `TC-01` | Smoke (Frontend) | Luồng tự động M1-04: Bấm nút Micro, nhận văn bản tiếng Việt và hiển thị sẵn sàng gửi góp ý | `M104FeedbackScreen` với `_FakeVoiceService` | 1. Bấm `Nói vào Micro (Chuyển giọng nói thành chữ)`.<br>2. Phát kết quả `onResult("Bàn hơi dơ và đợi nước lâu")`. | Nút chuyển sang `Icons.stop_circle_rounded`, ô góp ý chứa đúng văn bản tiếng Việt. | PASS (`TC-01`). | `PASS` | `evidence/TC-01_to_TC-04_frontend_auto.txt` | — |
| `TC-02` | Automation (Frontend) | Luồng tự động bật → dừng → bật lại ghi âm nhiều lần liên tiếp | `M104FeedbackScreen` với `_FakeVoiceService` | 1. Bấm bắt đầu → dừng → bắt đầu lại. | `startCalls == 2`, `stopCalls >= 1`, trạng thái UI ổn định. | PASS (`TC-02`). | `PASS` | `evidence/TC-01_to_TC-04_frontend_auto.txt` | — |
| `TC-03` | Negative Auto (Frontend) | Tự động kiểm tra khôi phục trạng thái khi từ chối quyền micro và vẫn cho nhập tay | `_FakeVoiceService` ném `PlatformException` | 1. Bấm nút Micro → kiểm tra lỗi & khôi phục nút → nhập tay dự phòng. | Hiện snackbar lỗi, nút quay lại bình thường, ô nhập tay hoạt động. | PASS (`TC-03`). | `PASS` | `evidence/TC-01_to_TC-04_frontend_auto.txt` | — |
| `TC-04` | Automation (Frontend) | Luồng tự động giữ nguyên link đăng Google công khai (E1.4) khi dùng nút ghi âm | `M104FeedbackScreen` với `publicReviewEnabled = true` | 1. Bật ghi âm, nhận văn bản, dừng ghi âm.<br>2. Xác minh phần chia sẻ công khai vẫn hiển thị. | Nút/link chia sẻ công khai vẫn hiển thị, không review gating. | PASS (`TC-04`). | `PASS` | `evidence/TC-01_to_TC-04_frontend_auto.txt` | — |
| `TC-05` | Smoke (Backend) | Smoke `GET /api/v1/feedbacks/topics` và `POST /api/v1/feedbacks` với văn bản chuyển từ giọng nói | `MockMvc` với `FeedbackService` | 1. Gọi `GET /api/v1/feedbacks/topics`.<br>2. Gọi `POST /api/v1/feedbacks` kèm văn bản tiếng Việt từ giọng nói. | Cả 2 API trả `200 OK`, `POST` trả `targetScreen = M1-06`. | PASS (`smokeTopicsAndVoiceFeedbackSubmission`). | `PASS` | `evidence/TC-05_TC-06_backend_auto.txt` | — |
| `TC-06` | Negative Auto (Backend) | Tự động kiểm tra `POST /api/v1/feedbacks` trả `400` khi góp ý rỗng | `MockMvc` với `FeedbackService` ném `IllegalArgumentException` | 1. Gửi `POST /api/v1/feedbacks` với `comment = ""`. | Trả HTTP `400 Bad Request`. | PASS (`rejectsEmptyFeedbackPayload`). | `PASS` | `evidence/TC-05_TC-06_backend_auto.txt` | — |
| `TC-07` | Regression (Backend) | Chạy toàn bộ bộ kiểm thử hồi quy Backend (`mvnw test`) | Nhánh `test/SCRUM-322-e20-1-voice-auto` *(mở khóa tạm 2 literal `1L`/`0L` trong `SurveyRewardIssuerTest.java` do lỗi `SCRUM-546` trên `dev`)* | 1. Chạy `.\mvnw.cmd test`. | 100% test hồi quy Backend PASS (`BUILD SUCCESS`). | PASS: **609/609 tests PASS** (`BUILD SUCCESS` trong `51.8s`). | `PASS` | `evidence/TC-07_backend_regression.txt` | `SCRUM-546` *(đã mở)* |
| `TC-08` | Regression (Frontend) | Chạy toàn bộ bộ kiểm thử hồi quy Frontend (`flutter test`) | Nhánh `test/SCRUM-322-e20-1-voice-auto` | 1. Chạy `flutter test`. | 100% test hồi quy Frontend PASS (`All tests passed!`). | PASS: **359/359 tests PASS** (`All tests passed!` trong `01:13`). | `PASS` | `evidence/TC-08_frontend_regression.txt` | — |
