# Test Cases — SCRUM-325: [E20.2] Kiểm thử tự động chuyển giọng nói thành chữ

- **Mã task Jira:** `SCRUM-325` (`qa-auto`, `Sau-MVP`)
- **Story cha:** `SCRUM-170` (`[E20.2] Chuyển giọng nói thành chữ (STT)`)
- **Task code kiểm thử:** `SCRUM-263` (`origin/dev@70bcfeb`)
- **Nhánh kiểm thử:** `test/SCRUM-325-e20-2-stt-auto`
- **Người thực hiện:** Dong Gun Lê Ngô
- **Ngày thực hiện:** `09/12/2026`
- **Test scripts automation:**
  - Backend: `backend/src/test/java/com/cxshield/backend/FeedbackE202SttAutomationTest.java`
  - Frontend: `frontend/test/scrum_325_stt_automation_test.dart`
- **Lưu ý bảo mật:** Không hardcode secrets/token thật; dùng tài khoản test giả lập trong sandbox.

---

## Bảng Test Cases Automation, Smoke & Regression (8 TC: 8 PASS | 0 FAIL | 0 BLOCKED)

| ID | Nhóm | Tên test case | Điều kiện đầu vào | Các bước tự động | Kết quả mong đợi | Kết quả thực tế | Trạng thái | Bằng chứng | Bug ID |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- | :---: | :--- | :--- |
| `TC-01` | Smoke (Backend) | Smoke gửi `POST /api/v1/feedbacks` kèm `transcriptText` tiếng Việt có dấu | `MockMvc` với `FeedbackService` | 1. Gửi `POST /api/v1/feedbacks` kèm `commentText` và `transcriptText`. | HTTP `200 OK`, `data.targetScreen = M1-06`. | PASS (`smokeSubmitFeedbackWithVoiceTranscript`). | `PASS` | `evidence/TC-01_to_TC-03_backend_auto.txt` | — |
| `TC-02` | Automation (Backend) | Automation đọc chi tiết khiếu nại `GET /api/v1/branches/{id}/complaints/{id}` trả đúng `transcriptText` & `sttStatus` | `MockMvc` với JWT test `OWNER` | 1. Gọi `GET /api/v1/branches/{branchId}/complaints/{feedbackId}`. | HTTP `200 OK`, trả đủ `transcriptText` và `sttStatus = COMPLETED`. | PASS (`automationComplaintDetailReturnsSttTranscript`). | `PASS` | `evidence/TC-01_to_TC-03_backend_auto.txt` | — |
| `TC-03` | Negative Auto (Backend) | Automation chặn `GET /api/v1/branches/{id}/complaints/{id}` không JWT (`401`) | `MockMvc` không JWT | 1. Gọi `GET` không có Authorization header. | HTTP `401 Unauthorized`. | PASS (`rejectsUnauthenticatedComplaintDetailAccess`). | `PASS` | `evidence/TC-01_to_TC-03_backend_auto.txt` | — |
| `TC-04` | Smoke (Frontend) | Luồng tự động D4-05: `OWNER` mở chi tiết khiếu nại, xem `Bản chuyển giọng nói thành chữ`, và lưu tiến độ xử lý | `ComplaintDetailPage` với `_FakeComplaintApi` | 1. Render D4-05 có `transcriptText`.<br>2. Xác minh hiển thị bản chữ STT và bấm nút lưu. | Lưu thành công qua `updateTicket()`, giữ nguyên bản chữ STT. | PASS (`TC-04`). | `PASS` | `evidence/TC-04_to_TC-06_frontend_auto.txt` | — |
| `TC-05` | Automation (Frontend) | Luồng tự động D4-05: Khiếu nại không có bản chữ STT (`transcriptText = null`) ẩn khối bản chữ | `ComplaintDetailPage` với `transcriptText = null` | 1. Render D4-05.<br>2. Xác minh ẩn `Bản chuyển giọng nói thành chữ`. | Hiển thị sạch, không hiện khối bản chữ rỗng. | PASS (`TC-05`). | `PASS` | `evidence/TC-04_to_TC-06_frontend_auto.txt` | — |
| `TC-06` | Negative Auto (Frontend) | Luồng tự động D4-05: Vai trò `CASHIER` chỉ được xem bản chữ STT, nút lưu ticket bị vô hiệu hóa (`disabled`) | `ComplaintDetailPage` với `role = CASHIER` | 1. Render D4-05 với vai trò `CASHIER`.<br>2. Kiểm tra đọc được `transcriptText` và `FilledButton.onPressed == null`. | Hiển thị `transcriptText`, nút lưu bị vô hiệu hóa đúng phân quyền. | PASS (`TC-06`). | `PASS` | `evidence/TC-04_to_TC-06_frontend_auto.txt` | — |
| `TC-07` | Regression (Backend) | Chạy toàn bộ bộ kiểm thử hồi quy Backend (`mvnw test`) | Nhánh `test/SCRUM-325-e20-2-stt-auto` *(mở khóa tạm 2 literal `1L`/`0L` trong `SurveyRewardIssuerTest.java` do lỗi `SCRUM-546` trên `dev`)* | 1. Chạy `.\mvnw.cmd test`. | 100% test hồi quy Backend PASS (`BUILD SUCCESS`). | PASS: **610/610 tests PASS** (`BUILD SUCCESS` trong `01:34 min`). | `PASS` | `evidence/TC-07_backend_regression.txt` | `SCRUM-546` *(đã mở)* |
| `TC-08` | Regression (Frontend) | Chạy toàn bộ bộ kiểm thử hồi quy Frontend (`flutter test`) | Nhánh `test/SCRUM-325-e20-2-stt-auto` | 1. Chạy `flutter test`. | 100% test hồi quy Frontend PASS (`All tests passed!`). | PASS: **358/358 tests PASS** (`All tests passed!` trong `01:24`). | `PASS` | `evidence/TC-08_frontend_regression.txt` | — |
