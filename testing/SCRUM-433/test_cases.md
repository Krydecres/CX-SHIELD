# Test Cases — SCRUM-433: [E22.2] Theo dõi khiếu nại (M2-06/D4-05)

- **Jira:** `SCRUM-433` (`qa-auto`, `Sau-MVP`)
- **Spec:** `e2e/scrum_433_e22_2_theo_doi_khieu_nai.spec.js`
- **Branch:** `eb66fee8-f5fe-4c94-b0dd-931a05da6ba8`
- **Biến môi trường:** `TEST_EMAIL`, `TEST_PASS`, `BRANCH_ID`, `COMPLAINT_ID` (tuỳ chọn), `RUN_WRITE_TESTS`, `RUN_UI_TESTS`

| TC | Tiêu chí | Precondition | Cách kiểm tra | Kết quả mong đợi |
|:---|:---|:---|:---|:---|
| TC-01 | Danh sách khiếu nại trả 200 | Đăng nhập thật | `GET /api/v1/branches/{branchId}/complaints` | 200, mảng JSON |
| TC-02 | Chi tiết khiếu nại trả 200 | Có ≥1 khiếu nại | `GET /complaints/{id}` (id đầu tiên hoặc `COMPLAINT_ID`) | 200, `id` khớp, status hợp lệ |
| TC-03 | Log xử lý trả 200 | Có ≥1 khiếu nại | `GET /complaints/{id}/logs` | 200, mảng JSON |
| TC-04 | ID không hợp lệ | — | `GET /complaints/not-a-uuid` | 400 hoặc 404 |
| TC-05 | Cập nhật ticket | `COMPLAINT_ID` + `RUN_WRITE_TESTS=true` | `PUT /complaints/{id}/ticket` `{status:IN_PROGRESS, note}` | 200/204 |
| TC-06 | Màn danh sách render | `RUN_UI_TESTS=true` + JWT | Mở `/#/complaints`, chờ canvas | App render canvas |

Ghi chú: TC-05/TC-06 mặc định SKIPPED để không thay đổi dữ liệu/chạy không cần UI. TC-06 bật bằng `RUN_UI_TESTS=true` và cần `TEST_EMAIL/TEST_PASS` để đính JWT vào `localStorage['flutter.cxshield.backend_auth']`.