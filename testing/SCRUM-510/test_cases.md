# Test Cases — SCRUM-510: [E33.2] Kiểm thử mã nguồn checklist thiết lập ban đầu

- **Story cha:** SCRUM-470 (`[E33.2] Checklist Thiết lập Ban đầu & Hướng dẫn Tương tác trong Ứng dụng`)
- **Task code liên quan:** SCRUM-486 (Dev: Hiếu Vũ Đức)
- **Loại kiểm thử:** White-box (`qa-wb`)
- **Nhánh test:** `test/SCRUM-510-e33-2-checklist` (tạo từ `origin/dev@69b1d9a`)
- **Tester:** Dong Gun Lê Ngô
- **Ngày lập:** 10/12/2026

| Mã TC | Phạm vi / Hàm kiểm thử | Tiền điều kiện | Dữ liệu đầu vào | Kết quả mong đợi | Kết quả thực tế | Trạng thái | Bug |
|---|---|---|---|---|---|---|---|
| TC-WB-510-01 | `OnboardingChecklistService.getChecklist` & `ensureDefaults` | Cơ sở mới chưa có dòng nào trong `onboarding_checklist_items` | Gọi `getChecklist` 2 lần liên tiếp với `OWNER` | Khởi tạo đúng 9 bước mặc định theo thứ tự `position 1..9`, đủ `screenCode`, `targetPath`, `targetLabel`, `required=true` cho `place` và `alert`; gọi lần 2 không tạo trùng | Khớp hoàn toàn | PASS | — |
| TC-WB-510-02 | `OnboardingChecklistService.ensureDefaults` backfill `targetPath`/`targetLabel` | Cơ sở có sẵn bước cũ với `targetPath=null`, `targetLabel=null` | Gọi `getChecklist` | Tự động điền lại `targetPath` và `targetLabel` tương ứng với `stepCode` | Khớp hoàn toàn | PASS | — |
| TC-WB-510-03 | `OnboardingChecklistService.markStep` & `reset` | Cơ sở đã có 9 bước | Đánh dấu hoàn thành 1 bước, bỏ qua 1 bước không bắt buộc (`qr`), sau đó gọi `reset()` | `completed` tăng lên 2 (`percent=22`), `completedAt`/`skippedAt` đúng; sau `reset()` toàn bộ về `completed=0`, `percent=0`, `finished=false` | Khớp hoàn toàn | PASS | — |
| TC-WB-510-04 | Cách ly cơ sở (`businessId`) trong `getChecklist` và `markStep` | User thuộc cơ sở A; cơ sở B có bước `stepB` | (1) Gọi `getChecklist(businessB)`; (2) Gọi `markStep(businessA, stepB.id)` | Cả 2 đều ném 404 (`BUSINESS_NOT_FOUND` / `STEP_NOT_FOUND`), không rò rỉ hoặc ghi chéo cơ sở | Khớp hoàn toàn | PASS | — |
| TC-WB-510-05 | Tính `percent` và `finished` khi hoàn tất 9/9 bước | Cơ sở có 9 bước | Đánh dấu hoàn thành tất cả 9 bước | `completed=9`, `total=9`, `percent=100`, `finished=true` | Khớp hoàn toàn | PASS | — |
| TC-WB-510-06 | `OnboardingChecklistService.markStep` với bước bắt buộc (`required=true`, `skipped=true`) | Bước `place` hoặc `alert` có `required=true` | Gọi `markStep(businessId, placeStep.id, true)` | Phải từ chối bằng HTTP `400 Bad Request` (không cho phép bỏ qua bước bắt buộc) | Cho phép `skipped=true` trên bước `required=true` và vẫn tính là `done` trong `percent` | FAIL | SCRUM-593 |
| TC-WB-510-07 | Phân quyền vai trò trong `reset()` / `markStep()` | User có vai trò `STAFF` (không phải `OWNER` / `BRANCH_MANAGER`) | Gọi `reset(token, staffId, businessId)` | Phải từ chối bằng HTTP `403 Forbidden` để nhân viên thường không xóa toàn bộ tiến độ checklist của cơ sở | Chỉ kiểm tra `requireMember()`, cho phép `STAFF` reset toàn bộ checklist cơ sở | FAIL | SCRUM-594 |
| TC-WB-510-08 | Frontend `ChecklistStep`, `ChecklistData`, `ChecklistApi` & `flutter analyze` | `frontend/lib/features/e33_2_onboarding_checklist` | Parse JSON đủ/thiếu trường, kiểm tra getter `done`, gọi `get/mark/reset` qua `MockClient` và chạy `flutter analyze` | Parse chính xác mọi trường, `done == (completed || skippedAt != null)`, `flutter analyze` 0 lỗi | Khớp hoàn toàn (`No issues found!`) | PASS | — |
