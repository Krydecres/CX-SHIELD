# Test Cases — SCRUM-374: [E9.2] Kiểm thử mã nguồn danh sách khách hàng phân nhóm

- **Mã task Jira:** `SCRUM-374` (`qa-wb`, `Sau-MVP`)
- **Story cha:** `SCRUM-147` (`[E9.2] Danh sách khách hàng phân nhóm`)
- **Task code kiểm thử:** `SCRUM-280` (`origin/dev@70bcfeb`)
- **Nhánh kiểm thử:** `test/SCRUM-374-e9-2-segments`
- **Người thực hiện:** Dong Gun Lê Ngô
- **Ngày thực hiện:** `09/12/2026`
- **Test scripts:**
  - Backend: `backend/src/test/java/com/cxshield/backend/segment/CustomerSegmentE92SourceTest.java` (cùng `CustomerSegmentServiceTest.java`)
  - Frontend (sẵn có): `frontend/test/customer_segments_page_test.dart`

---

## Bảng Test Cases Kiểm thử mã nguồn (8 TC: 7 PASS | 1 FAIL | 0 BLOCKED)

| ID | Nhóm | Tên test case | Điều kiện đầu vào | Các bước | Kết quả mong đợi | Kết quả thực tế | Trạng thái | Bằng chứng | Bug ID |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- | :---: | :--- | :--- |
| `TC-01` | Security (JWT) | Chặn `GET /api/v1/customer-segments` và `/{id}/complaints` khi không có JWT (`401`) | `MockMvc` không JWT | 1. Gọi cả 2 endpoint không Authorization header. | Trả HTTP `401 Unauthorized`. | PASS (`rejectsUnauthenticatedSegmentRequests`). | `PASS` | `evidence/TC-01_to_TC-05_backend_wb.txt` | — |
| `TC-02` | Authorization & Input | Chặn thiếu `branchId` (`400 BRANCH_ID_REQUIRED`) và chi nhánh không có quyền (`403 FORBIDDEN`) | `CustomerSegmentService` | 1. Gọi `branchId = null` → `400`.<br>2. Gọi chi nhánh không tìm thấy quyền → `403`. | Cô lập dữ liệu theo chi nhánh/cơ sở nghiêm ngặt. | PASS (`enforcesBranchIdAndBranchAccess`). | `PASS` | `evidence/TC-01_to_TC-05_backend_wb.txt` | — |
| `TC-03` | Boundary (Pagination) | Kiểm tra giá trị biên `page = Integer.MAX_VALUE` (`2147483647`), `size = 20` | `CustomerSegmentService` | 1. Gọi `listSegments(..., Integer.MAX_VALUE, 20)`. | Trả danh sách rỗng an toàn, không ném exception 500. | FAIL: `safePage * safeSize` (`CustomerSegmentService.java:50`) tràn số nguyên `int` thành số âm → ném `IndexOutOfBoundsException` (HTTP 500). | `FAIL` | `evidence/TC-01_to_TC-05_backend_wb.txt` | `SCRUM-578` |
| `TC-04` | Logic & Complaint History | Kiểm tra lọc theo nhóm (`PROMOTER`/`PASSIVE`/`DETRACTOR`), tìm theo tên/SĐT, xem lịch sử khiếu nại và chặn chéo cơ sở | `CustomerSegmentServiceTest` | 1. Chạy `CustomerSegmentServiceTest`. | Lọc và phân quyền lịch sử khiếu nại chính xác. | PASS (`CustomerSegmentServiceTest` 6/6). | `PASS` | `evidence/TC-01_to_TC-05_backend_wb.txt` | — |
| `TC-05` | Unit Test Coverage (BE) | Chạy toàn bộ suite Backend E9.2 (`CustomerSegmentE92SourceTest` + `CustomerSegmentServiceTest`) | Nhánh `test/SCRUM-374-e9-2-segments` | 1. Chạy `.\mvnw.cmd test "-Dtest=CustomerSegmentE92SourceTest,CustomerSegmentServiceTest"`. | 100% PASS (`BUILD SUCCESS`). | PASS: **9/9 PASS** (`BUILD SUCCESS`). | `PASS` | `evidence/TC-01_to_TC-05_backend_wb.txt` | — |
| `TC-06` | Frontend UI | Chạy widget test `customer_segments_page_test.dart` (Promoters, mở lịch sử khiếu nại, empty state Detractors, error banner) | `frontend/test/customer_segments_page_test.dart` | 1. Chạy `flutter test test/customer_segments_page_test.dart`. | 100% PASS. | PASS: **3/3 PASS** (`All tests passed!`). | `PASS` | `evidence/TC-06_to_TC-08_frontend_wb.txt` | — |
| `TC-07` | Security | Rà soát không hardcode secrets/token trong `segment/` và `d4_09_customer_segments/` | `origin/dev@70bcfeb` | 1. Rà soát mã nguồn E9.2. | 0 secret hardcode. | PASS. | `PASS` | `evidence/TC-01_to_TC-05_backend_wb.txt` | — |
| `TC-08` | Coding Conventions | Chạy `flutter analyze` trên `d4_09_customer_segments/` và `customer_segments_page_test.dart` | Nhánh `test/SCRUM-374-e9-2-segments` | 1. Chạy `flutter analyze`. | 0 lỗi và 0 cảnh báo. | PASS (`No issues found! (ran in 4.6s)`). | `PASS` | `evidence/TC-06_to_TC-08_frontend_wb.txt` | — |
