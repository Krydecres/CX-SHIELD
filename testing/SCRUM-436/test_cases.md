# Test Cases — SCRUM-436: [E31.1] Tự động gửi voucher đền bù

- **Jira:** `SCRUM-436` (`qa-auto`, `Sau-MVP`)
- **Spec:** `e2e/scrum_436_e31_1_gui_voucher_den_bu.spec.js`
- **Branch:** `eb66fee8-f5fe-4c94-b0dd-931a05da6ba8`
- **Biến môi trường:** `TEST_EMAIL`, `TEST_PASS`, `BRANCH_ID`, `COMPLAINT_ID`, `COMPENSATION_VOUCHER_ID`, `RUN_WRITE_TESTS`, `RUN_UI_TESTS`

| TC | Tiêu chí | Precondition | Cách kiểm tra | Kết quả mong đợi |
|:---|:---|:---|:---|:---|
| TC-01 | Danh sách khiếu nại (nguồn dữ liệu đền bù) | Đăng nhập thật | `GET /api/v1/branches/{branchId}/complaints` | 200, mảng JSON |
| TC-02 | Chi tiết khiếu nại | Có ≥1 khiếu nại | `GET /complaints/{id}` | 200, `id` khớp |
| TC-03 | Gán voucher đền bù cho ticket | `COMPLAINT_ID` + `COMPENSATION_VOUCHER_ID` + `RUN_WRITE_TESTS=true` | `PUT /complaints/{id}/ticket` với `compensationVoucherId` | 200/204; readback gán voucher |
| TC-04 | `compensationVoucherId` không hợp lệ | `COMPLAINT_ID` + `RUN_WRITE_TESTS=true` | `PUT /complaints/{id}/ticket` với `not-a-uuid` | 400/404/422 |
| TC-05 | Màn khiếu nại render | `RUN_UI_TESTS=true` + JWT | Mở `/#/complaints`, chờ canvas | App render canvas |

Ghi chú: TC-03/TC-04 mặc định SKIPPED vì chưa có `COMPENSATION_VOUCHER_ID` (không có endpoint tạo/đọc voucher trong phạm vi) và không bật write test. TC-05 bật bằng `RUN_UI_TESTS=true`, cần `TEST_EMAIL/TEST_PASS` để đính JWT.