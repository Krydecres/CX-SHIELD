# Test Cases — SCRUM-512: [E33.2] Kiểm thử tự động checklist thiết lập ban đầu

- **Story cha:** SCRUM-470 (`[E33.2] Checklist Thiết lập Ban đầu & Hướng dẫn Tương tác trong Ứng dụng`)
- **Task code liên quan:** SCRUM-486 (Dev: Hiếu Vũ Đức)
- **Loại kiểm thử:** Automation & Regression (`qa-auto`)
- **Nhánh test:** `test/SCRUM-512-e33-2-checklist-auto` (tạo từ `origin/dev@69b1d9a`)
- **Tester:** Dong Gun Lê Ngô
- **Ngày lập:** 10/12/2026

| Mã TC | Lớp kiểm thử | Kịch bản tự động | Kết quả mong đợi | Kết quả thực tế | Trạng thái |
|---|---|---|---|---|---|
| TC-AUTO-512-01 | Backend MockMvc (`OnboardingChecklistController`) | `GET /api/v1/onboarding-checklist?businessId={id}` cho chủ cơ sở mới | HTTP `200`, trả 9 bước mặc định kèm `screenCode`, `targetPath`, `targetLabel`, `completed=0`, `percent=0` | Khớp hoàn toàn | PASS |
| TC-AUTO-512-02 | Backend MockMvc (`OnboardingChecklistController`) | `POST /api/v1/onboarding-checklist/{stepId}?businessId={id}` (đánh dấu hoàn thành & bỏ qua bước) và `POST /api/v1/onboarding-checklist/reset?businessId={id}` | Tiến độ tăng lên `2/9 (22%)`, sau `reset` quay về `0/9 (0%)` | Khớp hoàn toàn | PASS |
| TC-AUTO-512-03 | Backend MockMvc (`OnboardingChecklistController`) | User không thuộc cơ sở gọi `GET /api/v1/onboarding-checklist?businessId={otherId}` | HTTP `404` với mã `BUSINESS_NOT_FOUND` | Khớp hoàn toàn | PASS |
| TC-AUTO-512-04 | Frontend API Flow (`ChecklistApi`) | Luồng đầy đủ: `get` -> `mark(skipped: false)` -> `mark(skipped: true)` -> `reset` -> xử lý lỗi HTTP 404 | Payload đúng định dạng, parse đủ `targetPath`/`targetLabel`/`percent`, ném `ApiException` khi 404 | Khớp hoàn toàn | PASS |
| TC-AUTO-512-05 | Full Regression Suite (Backend + Frontend) | Chạy toàn bộ bộ test hồi quy `mvnw test` (BE) và `flutter test` (FE) trên nhánh `test/SCRUM-512-e33-2-checklist-auto` | 100% test hồi quy BE và FE PASS, không phá vỡ chức năng hiện hữu | BE 749/749 PASS (`BUILD SUCCESS`), FE 400/400 PASS (`All tests passed!`) | PASS |
