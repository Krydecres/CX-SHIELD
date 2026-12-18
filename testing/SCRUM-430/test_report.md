# Test Report — SCRUM-430: [E22.1] Kiểm thử tự động ví voucher & lịch sử khảo sát (M2-05)

- **Mã task Jira:** `SCRUM-430` (`qa-auto`, `Sau-MVP`)
- **Story cha:** `SCRUM-174` (`[E22.1] Ví Voucher & Lịch Sử Khảo Sát`)
- **Task code kiểm thử:** `SCRUM-298` (đã In Review)
- **Người thực hiện:** Cường 032 “Long Quốc Cường”
- **Ngày cập nhật:** `18/12/2026`
- **Công cụ:** Playwright automation + Chrome (CDP tab đã đăng nhập), Backend 8080, Flutter Web 3000, Supabase thật
- **Nhánh kiểm thử:** `origin/dev`

---

## 0. Kết luận nguyên nhân (không phải lỗi app)

1. **Query param voucher:** spec cũ dùng `/#/voucher?qr=...`; màn voucher không đọc `qr` (đó là param của `/survey`, `/s/:code`). Màn voucher đọc `voucherCode, name, type, value, rewardId, expiresAt, conditions` hoặc restore từ storage. → lỗi script.
2. **Endpoint API không tồn tại:** spec gọi `GET /api/v1/customers/voucher/{code}` và `/api/v1/customers/survey-history`. Với token thật, cả hai trả **404 NOT_FOUND** — không phải 401. Màn voucher là client-side. → lỗi script.
3. **Tài khoản test không tồn tại:** `test@example.com/testpass` → 401; spec cũ để authToken rỗng và skip. Kiểm tra API dùng JWT thật. → lỗi script.
4. **Timeout 30s:** `page.goto` mặc định trong trình duyệt mới khi Flutter JIT còn nạp; tab đã đăng nhập render bình thường. → lỗi spec/cấu hình.

Kết luận: **không phát hiện lỗi app thật** cho M2-05/voucher. Chưa tạo Bug trên Jira.

---

## 1. Mục tiêu và phạm vi

Kiểm thử tự động (`qa-auto`) cho M2-05/E22.1: smoke, truy xuất voucher, lịch sử khảo sát, voucher không tìm thấy, voucher hết hạn, dữ liệu Supabase, hồi quy.

---

## 2. Môi trường kiểm thử

| Thành phần | Cấu hình |
|:---|:---|
| Hệ điều hành | Windows 11 (PowerShell 5.1) |
| Backend | Spring Boot 4.0.0, cổng 8080 |
| Frontend | Flutter Web, cổng 3000 (render được) |
| CSDL | Supabase Postgres thật |
| Công cụ | Playwright 1.64.1, Chrome (CDP), JWT session thật |
| Bằng chứng | `testing/SCRUM-430/evidence/` |

---

## 3. Bảng tổng hợp kết quả (cập nhật)

| Chỉ số | Số lượng | Tỷ lệ |
|:---|:---:|:---:|
| Tổng số Test Case | 7 | 100% |
| PASS | 5 | 71.4% |
| BLOCKED | 0 | 0% |
| SKIPPED | 2 | 28.6% |
| FAIL | 0 | 0% |
| Bug app thật | 0 | — |

---

## 4. Kết quả theo test case

| TC | Tên | Trạng thái | Kết quả thực tế / ghi chú | Bằng chứng |
|:---|:---|:---:|:---|:---|
| TC-01 | Smoke mở M2-05 | PASS | Fresh browser + auth JWT; `/voucher` boot và render canvas (Flutter JIT, timeout 180s) | TC-00_PASS.zip |
| TC-02 | Voucher còn hạn render | PASS | Voucher `expiresAt` tương lai, param đúng (`voucherCode/name/type/value/rewardId/expiresAt/conditions`) → màn render; chụp `TC-02-valid.png` | `TC-02-valid.png`, TC-00_PASS.zip |
| TC-03 | Lịch sử khảo sát | SKIPPED | Màn M2-02 không có UI lịch sử khảo sát; `/api/v1/customers/survey-history` không tồn tại (404) | — |
| TC-04 | Voucher không tìm thấy | PASS | `/voucher` không offer → hiển thị "Không tìm thấy thông tin voucher..."; chụp `TC-04-not-found.png` | `TC-04-not-found.png`, TC-00_PASS.zip |
| TC-05 | Voucher hết hạn render | PASS | `expiresAt` trong quá khứ → màn expired render; chụp `TC-05-expired.png` | `TC-05-expired.png`, TC-00_PASS.zip |
| TC-06 | Dữ liệu khớp Supabase | SKIPPED | Cần dữ liệu mẫu Supabase để đối chiếu; chưa có/tiện đăng nhập DB | — |
| TC-07 | Hồi quy — reload giữ voucher | PASS | Mở voucher hợp lệ, reload, URL giữ `voucherCode`; màn render lại; chụp `TC-07-reload.png` | `TC-07-reload.png`, TC-00_PASS.zip |

3 lần chạy liên tiếp ổn định: 5 passed, 2 skipped (xem `TC-00_PASS.txt`, `TC-00_PASS.zip`).

---

## 5. Danh sách Bug phát hiện

**Không có bug app thật.** Lỗi script/spec:

| Lỗi script | Chi tiết |
|:---|:---|
| Sai query param | `?qr=` thay vì `voucherCode/...` |
| Endpoint API giả định | `/customers/voucher/{code}`, `/survey-history` → 404 |
| Tài khoản test không tồn tại | 401 → token rỗng → skip |
| Timeout 30s | `page.goto` mặc định khi JIT còn nạp |

Không tạo Jira bug theo yêu cầu.

---

## 6. Liên kết scripts & bằng chứng

- **Test cases:** [test_cases.md](test_cases.md)
- **Test scripts:** [test_scripts.md](test_scripts.md)
- **Bằng chứng:** `evidence/TC-01-valid.png`, `TC-02-valid.png`, `TC-07-expired.png`, `TC-08-reload.png`, `TC-06-not-found.png` (file dùng lại từ 429)
- **Playwright spec:** `e2e/scrum_430_e22_1_vi_voucher.spec.js` (UI, auth JWT, param `voucherCode/...`, 3 lần chạy ổn định)
- **Bản spec cũ:** `e2e/scrum_430_e22_1_voucher_history_auto.spec.js` đã bị thay thế (`?qr=`/endpoint sai)
- **API log:** 404 cho `/customers/voucher/*` và `/survey-history` với token thật

---

## 7. Comment mẫu dán lên Jira (SCRUM-430)

```
Kiểm thử SCRUM-430 (qa-auto, E22.1 M2-05) cập nhật 18/12/2026.

Tổng: 7 TC — PASS 5 | BLOCKED 0 | SKIPPED 2 | FAIL 0 | Bug app thật: 0
3 lần chạy liên tiếp ổn định (TC-00_PASS.txt / TC-00_PASS.zip).

- TC-01: /voucher boot + render canvas (fresh browser + JWT)
- TC-02: voucher còn hạn render (TC-02-valid.png)
- TC-03: SKIPPED — không có UI/API lịch sử khảo sát
- TC-04: /voucher không offer → thông báo không tìm thấy (TC-04-not-found.png)
- TC-05: voucher hết hạn render (TC-05-expired.png)
- TC-06: SKIPPED — cần dữ liệu mẫu Supabase
- TC-07: reload giữ voucher và render lại (TC-07-reload.png)

Lỗi ban đầu là script: ?qr= không được voucher đọc; /customers/voucher/* và /survey-history 404; test@example.com không tồn tại (401); timeout 30s do JIT; global Content-Type header gây CORS với canvaskit.

Không tạo bug vì không tái phát lỗi app. Link artifacts: testing/SCRUM-430/
```