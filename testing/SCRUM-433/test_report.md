# Test Report — SCRUM-433: [E22.2] Theo dõi khiếu nại (M2-06/D4-05)

- **Jira:** `SCRUM-433` (`qa-auto`, `Sau-MVP`)
- **Spec:** `e2e/scrum_433_e22_2_theo_doi_khieu_nai.spec.js`
- **Ngày:** `18/12/2026`
- **Môi trường:** Backend 8080, Flutter Web 3000, Supabase thật, Chrome đã đăng nhập; Windows 11/PowerShell 5.1
- **Kết quả:** 3 lần chạy liên tiếp ổn định — mỗi lần 5 PASS, 1 SKIPPED, 0 FAIL

## Tổng hợp

| Chỉ số | Số lượng |
|:---|:---:|
| Tổng TC | 6 |
| PASS | 5 |
| SKIPPED | 1 |
| BLOCKED | 0 |
| FAIL | 0 |
| Bug app thật | 0 |

## Kết quả theo TC

| TC | Trạng thái | Ghi chú |
|:---|:---:|:---|
| TC-01 | PASS | `GET /branches/{branchId}/complaints` = 200, mảng |
| TC-02 | PASS | `GET /complaints/{id}` = 200, `id` khớp, status hợp lệ |
| TC-03 | PASS | `GET /complaints/{id}/logs` = 200, mảng |
| TC-04 | PASS | `GET /complaints/not-a-uuid` = 400/404 |
| TC-05 | SKIPPED | Bật bằng `RUN_WRITE_TESTS=true` + `COMPLAINT_ID`; mặc định không ghi dữ liệu |
| TC-06 | PASS | Bật bằng `RUN_UI_TESTS=true`; màn `/#/complaints` render canvas với JWT |

## Nguyên nhân lỗi ban đầu (không phải lỗi app)

- Spec cũ gọi endpoint sai `/api/v1/customers/...`; endpoint đúng là `/api/v1/branches/{branchId}/complaints`.
- Spec cũ không đính JWT/auth và dùng branch giả; đã dùng branch thật `eb66fee8-...` và `TEST_EMAIL/TEST_PASS`.
- Lần chạy đầu thấy TC-03 trả 502 tạm thời (backend/DB chập chờn); chạy lại PASS. Không tái phát trong 3 lần ổn định.
- TC-06 ban đầu fail canvas sau 15s do JIT/global CORS header; đã tăng timeout, đinh JWT, bỏ `Content-Type` global trong `playwright.config.js`.

## Bằng chứng

- `testing/SCRUM-433/evidence/TC-00_PASS.txt` — 3 run, `STABLE_3_RUNS=True`
- `testing/SCRUM-433/evidence/TC-00_PASS.zip` — HTML report 3 run cuối
- `test-results/` — error context (không commit)

## Comment Jira

```
Kiểm thử SCRUM-433 (qa-auto, E22.2) cập nhật 18/12/2026.
Tổng: 6 TC — PASS 5 | SKIPPED 1 | FAIL 0 | Bug app thật: 0. 3 run ổn định.
- TC-01/02/03/04: API list/detail/logs/invalid UUID đúng kỳ vọng (200/200/200/400-404).
- TC-05: SKIPPED (write test cần COMPLAINT_ID + RUN_WRITE_TESTS=true).
- TC-06: UI /complaints render với JWT (RUN_UI_TESTS=true).
Lỗi ban đầu là script/endpoint sai và flaky 502 tạm thời; không tạo bug.
Artifacts: testing/SCRUM-433/
```