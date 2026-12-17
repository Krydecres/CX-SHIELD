# Test Cases — SCRUM-323: [E20.2] Kiểm thử mã nguồn chuyển giọng nói thành chữ

- **Mã task Jira:** `SCRUM-323` (`qa-wb`, `Sau-MVP`)
- **Story cha:** `SCRUM-170` (`[E20.2] Chuyển giọng nói thành chữ (STT)`)
- **Task code kiểm thử:** `SCRUM-263` (`origin/dev@70bcfeb`)
- **Nhánh kiểm thử:** `test/SCRUM-323-e20-2-stt`
- **Người thực hiện:** Dong Gun Lê Ngô
- **Ngày thực hiện:** `09/12/2026`
- **Test scripts:**
  - Backend: `backend/src/test/java/com/cxshield/backend/FeedbackE202SttSourceTest.java`
  - Frontend: `frontend/test/scrum_323_stt_source_test.dart`

---

## Bảng Test Cases Kiểm thử mã nguồn (10 TC: 9 PASS | 1 FAIL | 0 BLOCKED)

| ID | Nhóm | Tên test case | Điều kiện đầu vào | Các bước | Kết quả mong đợi | Kết quả thực tế | Trạng thái | Bằng chứng | Bug ID |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- | :---: | :--- | :--- |
| `TC-01` | Logic & DB (`feedbacks`) | Lưu `transcript_text` đã trim và đặt `stt_status = "COMPLETED"` khi `transcriptText` hợp lệ | `FeedbackServiceImpl` với `transcriptText = "   Món ra hơi chậm   "` | 1. Gọi `submitFeedback(dto)`.<br>2. Bắt đối tượng `Feedback` truyền vào `feedbackRepository.save()`. | `saved.getTranscriptText() == "Món ra hơi chậm"` và `saved.getSttStatus() == "COMPLETED"`. | PASS (`savesTrimmedTranscriptWithCompletedStatusAndNoneWhenBlank`). | `PASS` | `evidence/TC-01_to_TC-05_backend_wb.txt` | — |
| `TC-02` | Logic & DB (`feedbacks`) | Đặt `transcript_text = null` và `stt_status = "NONE"` khi `transcriptText` toàn khoảng trắng | `FeedbackServiceImpl` với `transcriptText = "   "` | 1. Gọi `submitFeedback(dto)`.<br>2. Kiểm tra `Feedback` được lưu. | `saved.getTranscriptText() == null` và `saved.getSttStatus() == "NONE"`. | PASS (`savesTrimmedTranscriptWithCompletedStatusAndNoneWhenBlank`). | `PASS` | `evidence/TC-01_to_TC-05_backend_wb.txt` | — |
| `TC-03` | Input Validation | Chặn `transcriptText` vượt quá 1000 ký tự (giá trị biên `1001`) | `FeedbackServiceImpl` với `transcriptText` dài 1001 ký tự | 1. Gọi `submitFeedback(dto)`. | Ném `IllegalArgumentException` nhắc giới hạn 1000 ký tự, không lưu vào DB. | PASS (`rejectsTranscriptOver1000Characters`). | `PASS` | `evidence/TC-01_to_TC-05_backend_wb.txt` | — |
| `TC-04` | Security (JWT & Branch) | Chặn truy cập `GET /api/v1/branches/{branchId}/complaints/{feedbackId}` không JWT (`401`) và trả `transcriptText` khi có JWT (`200`) | `MockMvc` với `ComplaintController` | 1. Gọi `GET` không JWT → `401`.<br>2. Gọi `GET` có JWT → `200` kèm `transcriptText`, `sttStatus`. | Không JWT bị chặn `401`; có JWT trả đúng `transcriptText` và `sttStatus`. | PASS (`enforcesJwtAndReturnsTranscriptOnComplaintDetail`). | `PASS` | `evidence/TC-01_to_TC-05_backend_wb.txt` | — |
| `TC-05` | Unit Test Coverage | Chạy unit test sẵn có của `SCRUM-263` (`FeedbackControllerTest`) | `FeedbackControllerTest.java` | 1. Chạy `FeedbackControllerTest` cùng `FeedbackE202SttSourceTest`. | Toàn bộ test PASS (`BUILD SUCCESS`). | PASS: **15/15 PASS** (`FeedbackControllerTest` 12/12 + `FeedbackE202SttSourceTest` 3/3). | `PASS` | `evidence/TC-01_to_TC-05_backend_wb.txt` | — |
| `TC-06` | Frontend UI (D4-05) | `ComplaintDetailPage` hiển thị mục `Bản chuyển giọng nói thành chữ` khi `item.transcriptText` có dữ liệu | `ComplaintDetailPage` với `transcriptText` & `sttStatus = COMPLETED` | 1. Render `ComplaintDetailPage`.<br>2. Kiểm tra tiêu đề và nội dung bản chữ. | Hiển thị đầy đủ tiêu đề `Bản chuyển giọng nói thành chữ` và nội dung `transcriptText`. | PASS (`TC-06`). | `PASS` | `evidence/TC-06_to_TC-10_frontend_wb.txt` | — |
| `TC-07` | Frontend UI (D4-05) | `ComplaintDetailPage` ẩn mục `Bản chuyển giọng nói thành chữ` khi `transcriptText` là `null` | `ComplaintDetailPage` với `transcriptText = null` | 1. Render `ComplaintDetailPage`. | Không hiển thị khối bản chữ trống. | PASS (`TC-07`). | `PASS` | `evidence/TC-06_to_TC-10_frontend_wb.txt` | — |
| `TC-08` | Frontend API | `SurveyApiService.submitFeedback` chỉ gửi `transcriptText` (đã trim) khi không rỗng | `SurveyApiService` với `MockClient` | 1. Gọi với `"   "` → không có key `transcriptText`.<br>2. Gọi với `"  Bản chữ STT  "` → `"Bản chữ STT"`. | Tránh gửi rác rỗng lên backend, trim chuẩn xác. | PASS (`TC-08`). | `PASS` | `evidence/TC-06_to_TC-10_frontend_wb.txt` | — |
| `TC-09` | Frontend State Bug | Kiểm tra cờ `_hasVoiceTranscript` trên `M104FeedbackScreen` khi khách xóa hết bản chữ giọng nói và gõ tay lại | Rà soát `m1_04_feedback_screen.dart:49,125,216` | 1. Bật ghi âm (`_hasVoiceTranscript = true`).<br>2. Xóa sạch ô góp ý và gõ tay nội dung khác. | Cần reset `_hasVoiceTranscript = false` hoặc tách riêng bản chữ STT gốc để không gắn nhầm `stt_status = COMPLETED` cho văn bản gõ tay. | FAIL: `_hasVoiceTranscript` không bao giờ được reset về `false` sau khi đặt `true`, nên dòng 216 vẫn gửi `transcriptText = comment` (nội dung gõ tay). | `FAIL` | `evidence/TC-06_to_TC-10_frontend_wb.txt` | `SCRUM-572` |
| `TC-10` | Security & Coding | Kiểm tra `flutter analyze` trên các file E20.2 (`complaint_detail_page.dart`, `complaint_models.dart`, `scrum_323_stt_source_test.dart`) | Nhánh `test/SCRUM-323-e20-2-stt` | 1. Chạy `flutter analyze`. | 0 lỗi và 0 cảnh báo. | PASS (`No issues found! (ran in 3.0s)`). | `PASS` | `evidence/TC-06_to_TC-10_frontend_wb.txt` | — |
