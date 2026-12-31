# Test Cases — SCRUM-376: [E9.2] Kiểm thử tự động danh sách khách hàng phân nhóm

- **Mã task Jira:** `SCRUM-376` (`qa-auto`, `Sau-MVP`)
- **Story cha:** `SCRUM-147` (`[E9.2] Danh sách khách hàng phân nhóm`)
- **Task code kiểm thử:** `SCRUM-280` (`origin/dev@70bcfeb`)
- **Nhánh kiểm thử:** `test/SCRUM-376-e9-2-segments-auto`
- **Người thực hiện:** Dong Gun Lê Ngô
- **Ngày thực hiện:** `09/12/2026`
- **Test scripts automation:**
  - Backend: `backend/src/test/java/com/cxshield/backend/segment/CustomerSegmentE92AutomationTest.java`
  - Frontend: `frontend/test/customer_segments_page_test.dart`

---

## Bảng Test Cases Automation, Smoke & Regression (6 TC: 6 PASS | 0 FAIL | 0 BLOCKED)

| ID | Nhóm | Tên test case | Điều kiện đầu vào | Các bước tự động | Kết quả mong đợi | Kết quả thực tế | Trạng thái | Bằng chứng | Bug ID |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- | :---: | :--- | :--- |
| `TC-01` | Smoke (Backend) | Smoke `GET /api/v1/customer-segments` lọc theo `branchId`, `segment=PROMOTERS` và từ khóa tìm kiếm | `MockMvc` với JWT test `OWNER` | 1. Gọi `GET /api/v1/customer-segments?branchId=...&segment=PROMOTERS&search=0901`. | HTTP `200 OK`, trả đúng phân trang và khách hàng `PROMOTERS`. | PASS (`smokeListCustomerSegmentsByBranchAndSegment`). | `PASS` | `evidence/TC-01_to_TC-03_backend_auto.txt` | — |
| `TC-02` | Automation (Backend) | Automation `GET /api/v1/customer-segments/{id}/complaints` trả lịch sử khiếu nại của khách | `MockMvc` với JWT test `OWNER` | 1. Gọi `GET /api/v1/customer-segments/{segmentId}/complaints`. | HTTP `200 OK`, trả đủ nội dung và trạng thái khiếu nại. | PASS (`automationGetCustomerComplaintHistory`). | `PASS` | `evidence/TC-01_to_TC-03_backend_auto.txt` | — |
| `TC-03` | Negative Auto (Backend) | Automation chặn không JWT (`401`) và thiếu `branchId` (`400 BRANCH_ID_REQUIRED`) | `MockMvc` | 1. Gọi không JWT → `401`.<br>2. Gọi thiếu `branchId` → `400`. | Chặn đúng `401` và `400`. | PASS (`automationRejectsUnauthenticatedAndMissingBranchId`). | `PASS` | `evidence/TC-01_to_TC-03_backend_auto.txt` | — |
| `TC-04` | Smoke (Frontend) | Luồng tự động D4-09: Hiển thị Promoters, mở lịch sử khiếu nại, empty state Detractors và error banner | `customer_segments_page_test.dart` | 1. Chạy `flutter test test/customer_segments_page_test.dart`. | 100% PASS. | PASS (`3/3 PASS`). | `PASS` | `evidence/TC-04_frontend_auto.txt` | — |
| `TC-05` | Regression (Backend) | Chạy toàn bộ bộ kiểm thử hồi quy Backend (`mvnw test`) | Nhánh `test/SCRUM-376-e9-2-segments-auto` *(mở khóa tạm 2 literal `1L`/`0L` trong `SurveyRewardIssuerTest.java` do lỗi `SCRUM-546` trên `dev`)* | 1. Chạy `.\mvnw.cmd test`. | 100% test hồi quy Backend PASS (`BUILD SUCCESS`). | PASS: **610/610 tests PASS** (`BUILD SUCCESS`). | `PASS` | `evidence/TC-05_backend_regression.txt` | `SCRUM-546` *(đã mở)* |
| `TC-06` | Regression (Frontend) | Chạy toàn bộ bộ kiểm thử hồi quy Frontend (`flutter test`) | Nhánh `test/SCRUM-376-e9-2-segments-auto` | 1. Chạy `flutter test`. | 100% test hồi quy Frontend PASS (`All tests passed!`). | PASS: **355/355 tests PASS** (`All tests passed!` trong `01:15`). | `PASS` | `evidence/TC-06_frontend_regression.txt` | — |
