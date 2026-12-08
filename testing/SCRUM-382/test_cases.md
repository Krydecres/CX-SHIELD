# Test Cases — SCRUM-382: [E23.1] Kiểm thử tự động quản lý API key

- **Story:** SCRUM-176 [E23.1] Quản lý Mã Truy cập API — task code SCRUM-282 (commit `891d5ad`)
- **Loại kiểm thử:** Kiểm thử tự động (qa-auto) — API backend bằng Playwright
- **Script:** `e2e/scrum_282_api_keys.spec.js`
- **Phiên bản kiểm thử:** `dev` @ `70bcfeb`, backend localhost:8080 nối Supabase nhóm
- **Người thực hiện:** Phạm Hữu Đức
- **Ngày thực hiện:** 08/12/2026

## 1. Cách chạy

```
npx playwright test e2e/scrum_282_api_keys.spec.js
npx playwright show-report
```

- Nhóm A (TC-01..TC-05): không cần tài khoản.
- Nhóm B (TC-06..TC-12): cần biến môi trường `API_TOKEN`, `BUSINESS_ID`, `BRANCH_ID` (tuỳ chọn `OTHER_BRANCH_ID`) của một tài khoản OWNER thử nghiệm; thiếu thì Playwright tự bỏ qua (skipped). Script tự tạo key thử và tự thu hồi ở `afterAll`. Không ghi cứng token / mật khẩu.

## 2. Danh sách test case

| ID | Nhóm | Tên test case | Điều kiện đầu vào | Các bước | Kết quả mong đợi | Kết quả thực tế | Trạng thái | Bằng chứng | Bug ID |
| :-- | :-- | :-- | :-- | :-- | :-- | :-- | :-- | :-- | :-- |
| TC-01 | Tự động | Gọi API quản lý key khi chưa đăng nhập | — | `GET /api/v1/businesses/{b}/branches/{br}/api-keys` | 401 | 401 | **PASS** | `evidence/playwright-run-1..4*.txt`, `evidence/playwright-report.zip` | — |
| TC-02 | Tự động (luồng sai) | API ngoài thiếu `X-API-Key` | — | `GET /api/v1/external/reviews` | 401 `MISSING_API_KEY` | Đúng | **PASS** | như trên | — |
| TC-03 | Tự động (luồng sai) | `X-API-Key` chỉ có khoảng trắng | — | `GET /api/v1/external/customers` | 401 `MISSING_API_KEY` | Đúng | **PASS** | như trên | — |
| TC-04 | Tự động (luồng sai) | Key không tồn tại | Supabase nhóm | `GET /api/v1/external/reviews` với key giả | 401 `INVALID_API_KEY` | `Expected: 401, Received: 502` | **FAIL** | như trên | SCRUM-553 |
| TC-05 | Tự động (luồng sai) | `branchId` sai định dạng | — | `GET /api/v1/external/reviews?branchId=abc` | 400 | 400 | **PASS** | như trên | — |
| TC-06 | Tự động | Tạo key trả 201, plainKey `cxs_live_`, prefix 16 ký tự | Token OWNER | `POST .../api-keys` | 201 | Bỏ qua: chưa có token OWNER thử nghiệm trong biến môi trường; chạy tay cùng thao tác thì backend trả 502 | **BLOCKED** | `../SCRUM-380/evidence/api-09_owner-correct-path.txt` | SCRUM-553 |
| TC-07 | Tự động | Danh sách không trả plainKey / keyHash | Token OWNER | `GET .../api-keys` | 200, không có 2 trường | như TC-06 | **BLOCKED** | như trên | SCRUM-553 |
| TC-08 | Tự động (luồng sai) | Tên key rỗng | Token OWNER | `POST` `{"name":"   "}` | 400 | Bỏ qua (thiếu token). Chạy tay: 400 đúng | **BLOCKED** | như trên | — |
| TC-09 | Tự động (luồng sai) | Tên key 101 ký tự | Token OWNER | `POST` tên 101 ký tự | 400 | Bỏ qua (thiếu token). Chạy tay: 400 đúng | **BLOCKED** | như trên | — |
| TC-10 | Tự động | Dùng key đọc reviews / customers, size kẹp 100, chặn chi nhánh khác | Token OWNER | Tạo key → gọi `/external/reviews?size=500`, `/external/customers`, `?branchId=<khác>` | 200 `size=100`; 200; 403 `BRANCH_FORBIDDEN` | như TC-06 | **BLOCKED** | — | SCRUM-553 |
| TC-11 | Tự động | Thu hồi rồi tạo lại key | Token OWNER | Tạo → revoke → gọi API ngoài → regenerate → gọi lại | REVOKED; 401; key mới khác key cũ; 200 | như TC-06 | **BLOCKED** | — | SCRUM-553 |
| TC-12 | Tự động | Request log ghi lượt gọi, không chứa plain key | Token OWNER | `GET .../api-keys/logs?limit=20` | 200, có dòng, không chứa `cxs_live_` | như TC-06 | **BLOCKED** | — | SCRUM-553 |

## 3. Tổng hợp

- **Tổng:** 12 (luồng sai: 6) — **PASS:** 4 — **FAIL:** 1 — **BLOCKED:** 7 — **NOT RUN:** 0
- Độ ổn định: chạy 4 lần liên tiếp (12:46 ×3, 12:58 có HTML report) cho cùng kết quả 4 passed / 1 failed / 7 skipped.
- **Bug:** SCRUM-553
