# Test Report — SCRUM-320: [E20.1] Kiểm thử mã nguồn nút ghi âm góp ý

- **Mã task Jira:** `SCRUM-320` (`qa-wb`, `Sau-MVP`)
- **Story cha:** `SCRUM-169` (`[E20.1] Nút ghi âm góp ý bằng giọng nói`)
- **Task code kiểm thử:** `SCRUM-262` (`origin/dev@70bcfeb`)
- **Nhánh kiểm thử:** `test/SCRUM-320-e20-1-voice-record`
- **Người thực hiện:** Dong Gun Lê Ngô
- **Ngày lập báo cáo:** `09/12/2026`
- **Quy chuẩn áp dụng:** Test Plan CX-SHIELD v2.0 (07/12/2026)

---

## 1. Phạm vi kiểm thử mã nguồn (`qa-wb`)

- **Frontend:** `voice_recognition_service.dart`, `m1_04_feedback_screen.dart` (nút ghi âm góp ý, xử lý quyền micro, dọn dẹp tài nguyên khi `dispose` / dừng thu âm).
- **Backend:** `FeedbackController.java`, `FeedbackServiceImpl.java`, `FeedbackControllerTest.java` (tiếp nhận và lưu văn bản góp ý chuyển từ giọng nói vào `feedbacks`).

---

## 2. Tổng hợp kết quả

| Chỉ số | Số lượng | Tỷ lệ |
| :--- | :---: | :---: |
| **Tổng số Test Case** | **10** | **100%** |
| **PASS** | **7** | **70.0%** |
| **FAIL** | **3** (`TC-01`, `TC-03`, `TC-07`) | **30.0%** |
| **BLOCKED** | **0** | **0%** |
| **Bug phát hiện mới** | **3** (`SCRUM-569`, `SCRUM-570`, `SCRUM-571`) | — |

### Kết quả chạy lệnh thực tế
- Frontend E20.1 (`scrum_320_voice_feedback_source_test.dart`): **5/5 PASS** (`All tests passed!`); `flutter analyze` phát hiện 1 cảnh báo `non_constant_identifier_names` tại `voice_recognition_service.dart:116:8` — `evidence/TC-01_to_TC-07_frontend_wb.txt`.
- Backend E20.1 (`FeedbackE201SourceTest` + `FeedbackControllerTest`): **14/14 PASS** (`BUILD SUCCESS`, 31.1s) — `evidence/TC-08_to_TC-10_backend_wb.txt`.

---

## 3. Danh sách Bug đã tạo trên Jira

| Mã Bug Jira | Priority | Trạng thái | Tóm tắt | TC |
| :--- | :---: | :---: | :--- | :---: |
| **`SCRUM-569`** | High | `To Do` | `[E20.1][M1-04] Thiếu hoàn toàn unit/widget test cho nút ghi âm góp ý và VoiceRecognitionService (SCRUM-262)` | `TC-01` |
| **`SCRUM-570`** | High | `To Do` | `[E20.1][M1-04] Ghi âm giọng nói ghi đè mất toàn bộ nội dung góp ý khách đã nhập tay trước đó` | `TC-03` |
| **`SCRUM-571`** | Low | `To Do` | `[E20.1][VoiceRecognitionService] Vi phạm quy chuẩn đặt tên Dart (_onEnd_has_value) gây cảnh báo flutter analyze` | `TC-07` |
