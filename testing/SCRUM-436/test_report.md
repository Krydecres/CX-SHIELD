# Test Report — SCRUM-436: [E31.1] Tự động gửi voucher đền bù

- **Jira:** `SCRUM-436` (`qa-auto`, `Sau-MVP`)
- **Spec:** `e2e/scrum_436_e31_1_gui_voucher_den_bu.spec.js`
- **Ngày:** `18/12/2026`
- **Môi trường:** Backend 8080, Flutter Web 3000, Supabase thật, Chrome đã đăng nhập; Windows 11/PowerShell 5.1
- **Kết quả:** 3 lần chạy liên tiếp ổn định — mỗi lần 3 PASS, 2 SKIPPED, 0 FAIL

## Tổng hợp

| Chỉ số | Số lượng |
|:---|:---:|
| Tổng TC | 5 |
| PASS | 3 |
| SKIPPED | 2 |
| BLOCKED | 0 |
| FAIL | 0 |
| Bug app thật | 0 |

## Kết quả theo TC

| TC | Trạng thái | Ghi chú |
|:---|:---:|:---|
| TC-01 | PASS | `GET /branches/{branchId}/complaints` = 200, mảng |
| TC-02 | PASS | `GET /complaints/{id}` = 200, `id` khớp |
| TC-03 | SKIPPED | Cần `COMPENSATION_VOUCHER_ID` (không có endpoint tạo/đọc voucher trong phạm vi) và `RUN_WRITE_TESTS=true` |
| TC-04 | SKIPPED | Write test; cần `COMPLAINT_ID` + `RUN_WRITE_TESTS=true`, nên chưa kiểm tra validation `compensationVoucherId` không hợp lệ |
| TC-05 | PASS | Bật bằng `RUN_UI_TESTS=true`; màn `/#/complaints` render canvas với JWT (timeout 180s cho JIT) |

## Nguyên nhân ban đầu (không phải lỗi app)

- Spec cũ/partial không có auth cho UI và timeout 15s khi Flutter JIT; đã đinh JWT, tăng timeout, chờ canvas attached.
- Việc gán voucher đền bù bị chặn bởi thiếu voucher ID: không có endpoint tạo/đọc voucher trong phạm vi task; không bịa ID.
- Không có bug app; chưa tạo Jira bug.

## Bằng chứng

- `testing/SCRUM-436/evidence/TC-00_PASS.txt` — 3 run, `STABLE_3_RUNS=True`
- `testing/SCRUM-436/evidence/TC-00_PASS.zip` — HTML report 3 run cuối

## Comment Jira

```
Kiểm thử SCRUM-436 (qa-auto, E31.1) cập nhật 18/12/2026.
Tổng: 5 TC — PASS 3 | SKIPPED 2 | FAIL 0 | Bug app thật: 0. 3 run ổn định.
- TC-01/02: API list/detail khiếu nại = 200, dữ liệu khớp.
- TC-05: UI /complaints render với JWT (RUN_UI_TESTS=true).
- TC-03/TC-04: SKIPPED vì thiếu COMPENSATION_VOUCHER_ID và/chưa bật RUN_WRITE_TESTS; chưa tạo voucher giả.
Lỗi ban đầu là script thiếu auth/timeout; không tạo bug.
Artifacts: testing/SCRUM-436/
```