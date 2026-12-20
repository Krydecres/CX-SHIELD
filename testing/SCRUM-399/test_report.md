# Test Report — SCRUM-399: Kiểm thử chức năng cảnh báo khẩn (qa-bb)

- **Mã task Jira:** `SCRUM-399` (`qa-bb`, `Sau-MVP`)
- **Story cha:** `SCRUM-184` (`[E26.2] Cảnh báo khẩn gọi lại / SMS Flash`)
- **Task code kiểm thử:** `SCRUM-288` (đã In Review, gộp vào nhánh `dev`)
- **Người thực hiện:** Cường 032 “Long Quốc Cường”
- **Ngày cập nhật:** `19/12/2026`
- **Công cụ:** Playwright API black box, backend `http://localhost:8080`, Flutter Web `http://localhost:3000`, Supabase thật
- **Nhánh kiểm thử:** `origin/dev`

---

## 0. Kết luận

- **Tổng: 12 TC — PASS 12 | FAIL 0 | BLOCKED 0 | SKIP 0.**
- **Bug app thật: 2:** `BUG-399-01` (ACK trả 502, không lưu URGENT_ACK) và `BUG-399-02` (PUT settings yêu cầu 2 field read-only, 6 field editable nhận 400) — CẢ HAI ĐÃ FIX (SCRUM-632 Done, API retest xanh).
- Các lỗi ban đầu của spec cũ (sai route, settings là dialog, `test@example.com` 401, thiếu field, timeout) đã được sửa trong spec `e2e/scrum_399_e26_2_urgent_alert.spec.js` (11 test, 0 skip).

---

## 1. Mục tiêu và phạm vi kiểm thử

Kiểm thử hộp đen chức năng **X4-03 Cảnh báo khẩn** (E26.2): cấu hình SMS Flash/cuộc gọi, gửi thử, validation SĐT/kênh/quota, phân quyền quản lý, luồng tạo cảnh báo từ góp ý urgent, ACK, và privacy SĐT. Kết quả API được chạy bằng spec Playwright; màn Flutter được kiểm tra render ở `/alerts/urgent` (canvas).

---

## 2. Môi trường kiểm thử

| Thành phần | Cấu hình |
|---|---|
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
|:---|---:|:---:|
| Tổng số Test Case | 12 | 100% |
| PASS | 12 | 100% |
| FAIL | 0 | 0% |
| BLOCKED | 0 | 0% |
| SKIP | 0 | 0% |
| Bug app thật | 2 (đã FIX) | — |

---

## 4. Kết quả theo test case

| TC | Tên | Trạng thái | Kết quả thực tế / ghi chú | Bằng chứng |
|:---|:---|:---:|---|---|
| TC-01 | GET settings + GET danh sách cảnh báo | PASS | Cả hai 200; settings `enabled:false, phones:[]`; list là mảng | `final_run.log`, `TC-01.png` |
| TC-02 | PUT settings đủ 8 field -> 200/readback/khôi phục | PASS | 200; readback `enabled:true, phones:["0901234567"]`; sau test khôi phục `enabled:false, phones:[]` | `final_run.log` |
| TC-03 | PUT chỉ 6 field editable (thiếu 2 field read-only) | PASS | 200 và readback đúng (BUG-399-02 đã FIX — controller dùng `UrgentSettingsRequest` 6 field) | `final_run.log` |
| TC-04 | Gửi thử khi đã cấu hình | PASS | 200; `SMS_FLASH sent:false` + error `Chưa cấu hình nhà cung cấp SMS...` (môi trường, không lỗi app) | `final_run.log` |
| TC-05 | SĐT sai định dạng (`abc`, 9 số, 11 số) | PASS | Cả ba 400 `URGENT_PHONE_INVALID` | `final_run.log` |
| TC-06 | Bỏ trống SĐT khi bật | PASS | 400 `URGENT_PHONE_REQUIRED` | `final_run.log` |
| TC-07 | Không chọn kênh gửi | PASS | 400 `URGENT_CHANNEL_REQUIRED` | `final_run.log` |
| TC-08 | 6 SĐT / 5 SĐT (biên) | PASS | 6 số 400 `URGENT_PHONE_LIMIT`; 5 số 200 | `final_run.log` |
| TC-09 | CS_STAFF cấu hình | PASS | 403 `FORBIDDEN: Chỉ Chủ cơ sở hoặc Quản lý chi nhánh...` (GET/PUT) | `final_run.log` |
| TC-10 | Tạo góp ý urgent -> cảnh báo | PASS | Alert có `failedCount:1`, `errors` SMS chưa cấu hình, `customerPhone:"0905050600"` | `final_run.log` |
| TC-11 | ACK cảnh báo | PASS | 204; `acknowledgedAt` = `2026-12-19T15:25:35.056053Z`; `acknowledgedBy` = `Long Quốc Cường` (BUG-399-01 FIXED) | API retest: BUG-399-01-ACK-502.txt |
| TC-12 | Privacy SĐT | PASS | Notification recipient mask (`090****567`); API alert trả SĐT thật để bấm "Gọi khách" (theo thiết kế) | `final_run.log`, `TC-09.png` |

Cấu hình sau test: `enabled:false`, `phones:[]` (PUT 200). TC-10/TC-11 tạo 2 góp ý urgent QA (`8d4ac400-...`, `e11eea0a-...`) trên responseId test; không dùng dữ liệu khách thật.

---

## 5. Danh sách Bug phát hiện

### BUG-399-01 — ACK cảnh báo khẩn trả 502 UPSTREAM_ERROR (High) — FIXED
- **Vị trí:** `backend/src/main/java/com/cxshield/backend/urgent/UrgentAlertService.java:283-300` (dòng 311 `values.put("recipient", userId.toString())`, dòng 316 `values.put("status", "DELIVERED")`).
- **Triệu chứng (trước fix):** `POST /api/v1/businesses/{businessId}/branches/{branchId}/urgent-alerts/{feedbackId}/acknowledge` -> 502 `UPSTREAM_ERROR`; GET alert vẫn `acknowledgedAt:null`; không có `URGENT_ACK`.
- **Nguyên nhân:** `notifications.recipient` là cột NOT NULL nhưng `acknowledge()` không ghi cột này nên insert bị CSDL từ chối. `DELIVERED` là giá trị hợp lệ trong enum `public.delivery_status`.
- **Sửa:** Ghi `recipient` = userId (người xác nhận), `read_at` = Instant. SCRUM-632 Done.
- **Retest:** API thật xác nhận ACK → 204, `acknowledgedAt` lưu đúng, `acknowledgedBy` = Long Quốc Cường.
- **Repro:** `testing/SCRUM-399/evidence/BUG-399-01-ACK-502.txt` (trước fix).

### BUG-399-02 — PUT settings yêu cầu 2 field read-only (Medium) — FIXED
- **Vị trí:** `UrgentAlertController.java:62` (`@RequestBody UrgentSettingsRequest`), `UrgentAlertService.java:61-72` (record 6 thành phần), `GlobalExceptionHandler.java:82-99` (400 chung cho `HttpMessageNotReadableException`).
- **Triệu chứng (trước fix):** PUT 6 field editable (`enabled, phones, smsFlash, voiceCall, onUrgentCallback, onCrisis`) -> 400 chung; thêm `smsConfigured:false, voiceConfigured:false` -> 200.
- **Nguyên nhân:** request DTO dùng record 6 thành phần, không bắt buộc 2 field read-only do server tính.
- **Sửa:** Controller dùng `UrgentSettingsRequest` (6 field), `@JsonIgnoreProperties(ignoreUnknown = true)`. `toSettings()` gán default `smsConfigured=false, voiceConfigured=false`.
- **Retest:** API thật xác nhận PUT 6 field → 200.
- **Repro:** `testing/SCRUM-399/evidence/BUG-399-02-6FIELD-400.txt` (trước fix).

---

## 6. Liên kết scripts & bằng chứng

- **Test cases:** [test_cases.md](test_cases.md)
- **Test scripts:** [test_scripts.md](test_scripts.md)
- **Playwright spec:** `e2e/scrum_399_e26_2_urgent_alert.spec.js` (11 test, 0 skip)
- **Run log:** `testing/SCRUM-399/evidence/final_run.log`
- **Run summary/zip:** `evidence/TC-00_RUN.txt`, `evidence/TC-00_RUN.zip`
- **Bug evidence:** `evidence/TC-03_FAIL.txt`, `evidence/TC-11_FAIL.txt`, `evidence/BUG-399-01-ACK-502.txt`, `evidence/BUG-399-02-6FIELD-400.txt`, `evidence/run-artifacts/`
- **Màn hình:** `evidence/TC-01.png`, `evidence/TC-09.png` (danh sách cảnh báo/UI)
