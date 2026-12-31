# Test Report — SCRUM-323: [E20.2] Kiểm thử mã nguồn chuyển giọng nói thành chữ

- **Mã task Jira:** `SCRUM-323` (`qa-wb`, `Sau-MVP`)
- **Story cha:** `SCRUM-170` (`[E20.2] Chuyển giọng nói thành chữ (STT)`)
- **Task code kiểm thử:** `SCRUM-263` (`origin/dev@70bcfeb`)
- **Nhánh kiểm thử:** `test/SCRUM-323-e20-2-stt`
- **Người thực hiện:** Dong Gun Lê Ngô
- **Ngày lập báo cáo:** `09/12/2026`
- **Quy chuẩn áp dụng:** Test Plan CX-SHIELD v2.0 (07/12/2026)

---

## 1. Tổng hợp kết quả

| Chỉ số | Số lượng | Tỷ lệ |
| :--- | :---: | :---: |
| **Tổng số Test Case** | **10** | **100%** |
| **PASS** | **9** | **90.0%** |
| **FAIL** | **1** (`TC-09`) | **10.0%** |
| **BLOCKED** | **0** | **0%** |
| **Bug phát hiện mới** | **1** (`SCRUM-572`) | — |

### Kết quả chạy lệnh thực tế
- Backend E20.2 (`FeedbackE202SttSourceTest` + `FeedbackControllerTest`): **15/15 PASS** (`BUILD SUCCESS`, 34.8s) — `evidence/TC-01_to_TC-05_backend_wb.txt`.
- Frontend E20.2 (`scrum_323_stt_source_test.dart`): **3/3 PASS**, `flutter analyze`: **No issues found!** — `evidence/TC-06_to_TC-10_frontend_wb.txt`.

---

## 2. Bug đã tạo trên Jira

| Mã Bug Jira | Priority | Trạng thái | Tóm tắt | TC |
| :--- | :---: | :---: | :--- | :---: |
| **`SCRUM-572`** | Medium | `To Do` | `[E20.2][M1-04] Cờ _hasVoiceTranscript không được reset khi khách xóa bản chữ giọng nói và gõ tay lại, gây lưu nhầm stt_status=COMPLETED` | `TC-09` |
