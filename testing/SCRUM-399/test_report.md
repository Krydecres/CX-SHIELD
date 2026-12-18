# Test Report — SCRUM-399: [E26.2] Kiểm thử chức năng cảnh báo khẩn gọi lại / SMS Flash (X4-03)

- **Mã task Jira:** `SCRUM-399` (`qa-bb`, `Sau-MVP`)
- **Story cha:** `SCRUM-184` (`[E26.2] Cảnh báo khẩn gọi lại / SMS Flash`)
- **Task code kiểm thử:** `SCRUM-288` (đã In Review, gộp vào nhánh `dev`)
- **Người thực hiện:** Cường 032 “Long Quốc Cường”
- **Ngày cập nhật:** `18/12/2026`
- **Công cụ:** Playwright API black box, backend `http://localhost:8080`, Flutter Web `http://localhost:3000`, Supabase thật
- **Nhánh kiểm thử:** `origin/dev`

---

## 0. Kết luận

- **Tổng: 12 TC — PASS 10 | FAIL 2 | BLOCKED 0 | SKIP 0.**
- **Bug app thật: 2:** `BUG-399-01` (ACK trả 502, không lưu URGENT_ACK) và `BUG-399-02` (PUT settings yêu cầu 2 field read-only, 6 field editable nhận 400).
- Không còn BLOCKED/SKIP. Các lỗi ban đầu của spec cũ (sai route, settings là dialog, `test@example.com` 401, thiếu field, timeout) đã được sửa trong spec `e2e/scrum_399_e26_2_urgent_alert.spec.js` (11 test, 0 skip).
- Chưa tạo Jira Bug theo yêu cầu; mô tả/line/repo/evidence để bàn cho `SCRUM-288` (dev).

---

## 1. Mục tiêu và phạm vi kiểm thử

Kiểm thử hộp đen chức năng **X4-03 Cảnh báo khẩn** (E26.2): cấu hình SMS Flash/cuộc gọi, gửi thử, validation SĐT/kênh/quota, phân quyền quản lý, luồng tạo cảnh báo từ góp ý urgent, ACK, và privacy SĐT. Kết quả API được chạy bằng spec Playwright; màn Flutter được kiểm tra render ở `/alerts/urgent` (canvas).

---

## 2. Môi trường kiểm thử

| Thành phần | Cấu hình |
|:---|:---|
| Hệ điều hành | Windows 11 (PowerShell 5.1) |
| Backend | Spring Boot 4.0.0, cổng 8080 (đang listen) |
| Frontend | Flutter Web, cổng 3000 (đang listen; render được trên tab Chrome đã đăng nhập) |
| CSDL | Supabase Postgres thật |
| Công cụ | Playwright, Node 24, Chrome CDP `localhost:9222`, JWT session thật |
| Business/Branch | `fc271221-b125-4ee0-9931-4b77369ced94` / `eb66fee8-f5fe-4c94-b0dd-931a05da6ba8` |
| Bằng chứng | `testing/SCRUM-399/evidence/` |

---

## 3. Bảng tổng hợp kết quả (cập nhật)

| Chỉ số | Số lượng | Tỷ lệ |
|:---|:---:|:---:|
| Tổng số Test Case | 12 | 100% |
| PASS | 10 | 83.3% |
| FAIL | 2 | 16.7% |
| BLOCKED | 0 | 0% |
| SKIP | 0 | 0% |
| Bug app thật | 2 | — |

Run cuối: `9 passed, 2 failed` (11 test trong spec; TC-12 là case checklist/privacy, không phải test Playwright riêng). Spec không có `test.skip`.

---

## 4. Kết quả theo test case

| TC | Tên | Trạng thái | Kết quả thực tế / ghi chú | Bằng chứng |
|:---|:---|:---:|:---|:---|
| TC-01 | GET settings + GET danh sách cảnh báo | PASS | Cả hai 200; settings `enabled:false, phones:[]`; list là mảng | `final_run.log`, `TC-01.png` |
| TC-02 | PUT settings đủ 8 field -> 200/readback/khôi phục | PASS | 200; readback `enabled:true, phones:["0901234567"]`; sau test khôi phục `enabled:false, phones:[]` | `final_run.log` |
| TC-03 | PUT chỉ 6 field editable (thiếu 2 field read-only) | **FAIL** | 400 `BAD_REQUEST: Yêu cầu không hợp lệ hoặc thiếu tham số bắt buộc.`; mong đợi 200 | `TC-03_FAIL.txt`, `BUG-399-02-6FIELD-400.txt` |
| TC-04 | Gửi thử khi đã cấu hình | PASS | 200; `SMS_FLASH sent:false` + error `Chưa cấu hình nhà cung cấp SMS...` (môi trường, không lỗi app) | `final_run.log` |
| TC-05 | SĐT sai định dạng (`abc`, 9 số, 11 số) | PASS | Cả ba 400 `URGENT_PHONE_INVALID` | `final_run.log` |
| TC-06 | Bỏ trống SĐT khi bật | PASS | 400 `URGENT_PHONE_REQUIRED` | `final_run.log` |
| TC-07 | Không chọn kênh gửi | PASS | 400 `URGENT_CHANNEL_REQUIRED` | `final_run.log` |
| TC-08 | 6 SĐT / 5 SĐT (biên) | PASS | 6 số 400 `URGENT_PHONE_LIMIT`; 5 số 200 | `final_run.log` |
| TC-09 | CS_STAFF cấu hình | PASS | 403 `FORBIDDEN: Chỉ Chủ cơ sở hoặc Quản lý chi nhánh...` (GET/PUT) | `final_run.log` |
| TC-10 | Tạo góp ý urgent -> cảnh báo | PASS | Alert có `failedCount:1`, `errors` SMS chưa cấu hình, `customerPhone:"0905050600"` | `final_run.log` |
| TC-11 | ACK cảnh báo | **FAIL** | 502 `UPSTREAM_ERROR: Không kết nối được cơ sở dữ liệu...`; mong đợi 204 + `acknowledgedAt` | `TC-11_FAIL.txt`, `BUG-399-01-ACK-502.txt` |
| TC-12 | Privacy SĐT | PASS | Notification recipient mask (`090****567`); API alert trả SĐT thật để bấm "Gọi khách" (theo thiết kế) | `final_run.log`, `TC-09.png` |

Cấu hình sau test: `enabled:false`, `phones:[]` (PUT 200). TC-10/TC-11 tạo 2 góp ý urgent QA (`8d4ac400-...`, `e11eea0a-...`) trên responseId test; không dùng dữ liệu khách thật.

---

## 5. Danh sách Bug phát hiện

### BUG-399-01 — ACK cảnh báo khẩn trả 502 UPSTREAM_ERROR (High)
- **Vị trí:** `backend/src/main/java/com/cxshield/backend/urgent/UrgentAlertService.java:283-300` (dòng 297 `values.put("status", "DELIVERED")`, dòng 299 `repository.insertNotification(values)`).
- **Triệu chứng:** `POST /api/v1/businesses/{businessId}/branches/{branchId}/urgent-alerts/{feedbackId}/acknowledge` -> 502 `UPSTREAM_ERROR`; GET alert vẫn `acknowledgedAt:null`; không có `URGENT_ACK`.
- **Nguyên nhân khả dĩ:** `notifications.status` là enum `public.delivery_status`; `"DELIVERED"` có thể không nằm trong enum (hoặc ràng buộc CSDL khác). Cần kiểm tra enum thật trên Supabase và log lỗi insert.
- **Repro:** `TC-11_FAIL.txt`, `BUG-399-01-ACK-502.txt`, error-context trong `evidence/run-artifacts`.
- **Tác động:** người quản lý bấm "Đã xử lý" nhưng cảnh báo vẫn open; không có nhật ký xử lý.
- **Đề xuất:** dùng trạng thái hợp lệ (SENT) hoặc thêm `DELIVERED` nếu thiết kế; thêm integration test ACK trên Supabase thật.

### BUG-399-02 — PUT settings yêu cầu 2 field read-only (Medium)
- **Vị trí:** `UrgentAlertController.java:59-63` (`@RequestBody UrgentSettings`), `UrgentAlertService.java:60-61` (record 8 thành phần), `GlobalExceptionHandler.java:82-99` (400 chung cho `HttpMessageNotReadableException`).
- **Triệu chứng:** PUT 6 field editable (`enabled, phones, smsFlash, voiceCall, onUrgentCallback, onCrisis`) -> 400 chung; thêm `smsConfigured:false, voiceConfigured:false` -> 200.
- **Nguyên nhân:** request DTO dùng chung record 8 field, gồm 2 field read-only do server tính; Jackson record thiếu field -> `HttpMessageNotReadableException` -> 400.
- **Repro:** `TC-03_FAIL.txt`, `BUG-399-02-6FIELD-400.txt`, error-context trong `evidence/run-artifacts`.
- **Tác động:** client/Postman/gateway gửi đúng field cấu hình bị 400; tài liệu API dễ nhầm.
- **Đề xuất:** tách `UrgentSettingsRequest` (6 field) và `UrgentSettingsResponse` (8 field), hoặc đặt default/loại field read-only khỏi request DTO.

**Không tạo Jira Bug theo yêu cầu.** Nếu được duyệt, tạo Bug trên `SCRUM-288` (dev) với mô tả/line/repro/evidence ở trên.

---

## 6. Liên kết scripts & bằng chứng

- **Test cases:** [test_cases.md](test_cases.md)
- **Test scripts:** [test_scripts.md](test_scripts.md)
- **Playwright spec:** `e2e/scrum_399_e26_2_urgent_alert.spec.js` (11 test, 0 skip)
- **Run log:** `testing/SCRUM-399/evidence/final_run.log`
- **Run summary/zip:** `evidence/TC-00_RUN.txt`, `evidence/TC-00_RUN.zip`
- **Bug evidence:** `evidence/TC-03_FAIL.txt`, `evidence/TC-11_FAIL.txt`, `evidence/BUG-399-01-ACK-502.txt`, `evidence/BUG-399-02-6FIELD-400.txt`, `evidence/run-artifacts/`
- **Màn hình:** `evidence/TC-01.png`, `evidence/TC-09.png` (danh sách cảnh báo/UI)

---

## 7. Comment mẫu dán lên Jira (SCRUM-399)

```
Kiểm thử SCRUM-399 (qa-bb, E26.2 X4-03) cập nhật 18/12/2026.

Tổng: 12 TC — PASS 10 | FAIL 2 | BLOCKED 0 | SKIP 0
Bug app thật: 2 (BUG-399-01, BUG-399-02)

Đã xác thực bằng API/token thật:
- TC-01/02/04/05/06/07/08/09/10/12: PASS (settings 200/readback, validation 400 đúng mã, biên 5/6 số, CS_STAFF 403 DENIED, trigger urgent tạo alert failedCount=1, notification recipient mask)
- TC-03: FAIL — PUT chỉ 6 field editable nhận 400 BAD_REQUEST; cần 2 field read-only smsConfigured/voiceConfigured (BUG-399-02)
- TC-11: FAIL — POST acknowledge trả 502 UPSTREAM_ERROR, không lưu URGENT_ACK (BUG-399-01)

Cấu hình đã khôi phục: enabled:false, phones:[]. TC-10/TC-11 tạo 2 góp ý urgent QA trên responseId test.
Link artifacts: testing/SCRUM-399/evidence/ (TC-00_RUN.zip, TC-03_FAIL.txt, TC-11_FAIL.txt, BUG-399-01/02, final_run.log)
Đề xuất: tạo Bug trên SCRUM-288 (dev) cho BUG-399-01/02 nếu được duyệt.
```