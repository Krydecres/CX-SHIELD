# Test Cases — SCRUM-399: [E26.2] Kiểm thử chức năng cảnh báo khẩn gọi lại / SMS Flash (X4-03)

- **Jira Ticket:** `SCRUM-399` (Nhãn: `qa-bb`, `Sau-MVP`)
- **Story cha:** `SCRUM-184` (`[E26.2] Cảnh báo khẩn gọi lại / SMS Flash`)
- **Task code đối ứng:** `SCRUM-288` (đã In Review, gộp vào nhánh `dev`)
- **Người thực hiện:** Cường 032 “Long Quốc Cường”
- **Công cụ:** Playwright + API (black box), backend `http://localhost:8080`, Flutter Web `http://localhost:3000`, Supabase thật
- **Thư mục bằng chứng:** `testing/SCRUM-399/evidence/`

---

## 0. Đường dẫn, tài khoản và dữ liệu kiểm thử

- Route X4-03 thật: `/alerts/urgent` (không phải `/urgent-alerts`).
- Cấu hình SMS Flash/cuộc gọi là **dialog** trên màn X4-03 (`urgent_alerts_page.dart:126-139`), không có `/settings` con.
- Business/branch dùng cho test: `fc271221-b125-4ee0-9931-4b77369ced94` / `eb66fee8-f5fe-4c94-b0dd-931a05da6ba8`.
- Tài khoản quản lý: `TEST_EMAIL`/`TEST_PASS` (không hardcode mật khẩu trong repo). Phiên đã đăng nhập tồn tại ở Chrome tab `http://localhost:3000/#/alerts/urgent`.
- Tài khoản CS_STAFF tự tạo trong spec: `qa.cx.staff.<ngày>@example.test` / `QaTest12345`, thêm `CS_STAFF` vào branch bằng quyền OWNER.
- `RESPONSE_ID` dùng cho TC-10/TC-11: `18f7ef9a-22e7-4bf0-9ee7-b878e5ee6625` (kết quả khảo sát thật trong DB, dùng để tạo góp ý urgent QA).
- Ghi chú: `test@example.com/testpass` không tồn tại (401) — không dùng.
- Payload settings đủ 8 field: `enabled, phones, smsFlash, voiceCall, onUrgentCallback, onCrisis, smsConfigured, voiceConfigured`. Hai field cuối là read-only do server tính.

---

## 1. Bảng Test Cases chi tiết

| ID | Nhóm | Tên test case | Điều kiện đầu vào | Các bước | Kết quả mong đợi | Kết quả thực tế | Trạng thái | Bằng chứng | Bug ID |
|:---|:---|:---|:---|:---|:---|:---|:---:|:---|:---|
| **TC-01** | Chức năng | GET settings và GET danh sách cảnh báo trả 200 | Quản lý, backend/DB thật | 1. `GET /urgent-alerts/settings`<br>2. `GET /urgent-alerts?openOnly=true&days=7` | Cả hai 200; settings có `enabled/phones`; list là mảng | 200/200; settings có `enabled:false, phones:[]`; list mảng | **PASS** | `final_run.log`, `TC-01.png` | — |
| **TC-02** | Chức năng | PUT settings đủ 8 field -> 200 và đọc lại đúng; khôi phục sau | Quản lý | 1. PUT đủ 8 field (`enabled:true`, `phones:["0901234567"]`, SMS on)<br>2. GET readback<br>3. afterAll khôi phục `enabled:false, phones:[]` | 200; readback đúng; cuối test khôi phục | 200; readback đúng; settings về `enabled:false, phones:[]` | **PASS** | `final_run.log` | — |
| **TC-03** | API contract | Body chỉ 6 field editable (thiếu `smsConfigured`/`voiceConfigured`) -> 200 | Quản lý | PUT 6 field editable, không có 2 field read-only | 200 và readback đúng | 400 `BAD_REQUEST: Yêu cầu không hợp lệ hoặc thiếu tham số bắt buộc.` | **FAIL** | `TC-03_FAIL.txt`, `BUG-399-02-6FIELD-400.txt` | `BUG-399-02` |
| **TC-04** | Chức năng | Gửi thử cảnh báo khi đã cấu hình -> 200 kèm SENT/FAILED | Đã cấu hình ít nhất 1 SĐT | 1. PUT bật SMS + 1 SĐT<br>2. `POST /settings/test`<br>3. Kiểm tra deliveries; sau đó khôi phục | 200; mảng delivery có `channel/recipient/sent/error`; nếu chưa cấu hình provider: `sent:false` + error rõ ràng | 200; `SMS_FLASH sent:false`, error `Chưa cấu hình nhà cung cấp SMS (SMS_API_URL / SMS_API_KEY).` (môi trường) | **PASS** | `final_run.log` | — |
| **TC-05** | Negative | Số điện thoại sai định dạng -> 400 | Quản lý | PUT với `abc`, `090123456` (9 số), `09012345678` (11 số) | 400 `URGENT_PHONE_INVALID` từng trường | Cả ba 400 `URGENT_PHONE_INVALID` | **PASS** | `final_run.log` | — |
| **TC-06** | Negative | Bỏ trống SĐT khi bật -> 400 | Quản lý | PUT `enabled:true`, `phones:[]` | 400 `URGENT_PHONE_REQUIRED` | 400 `URGENT_PHONE_REQUIRED` | **PASS** | `final_run.log` | — |
| **TC-07** | Negative | Không chọn kênh gửi -> 400 | Quản lý | PUT có SĐT nhưng `smsFlash:false`, `voiceCall:false` | 400 `URGENT_CHANNEL_REQUIRED` | 400 `URGENT_CHANNEL_REQUIRED` | **PASS** | `final_run.log` | — |
| **TC-08** | Boundary | 6 SĐT -> 400; 5 SĐT -> 200 (biên trên) | Quản lý | PUT 6 số; PUT 5 số | 400 `URGENT_PHONE_LIMIT`; 200 với 5 số | 400 limit; 200 với 5 số | **PASS** | `final_run.log` | — |
| **TC-09** | Authorization | CS_STAFF không cấu hình được -> 403 DENIED | Quản lý tạo tài khoản CS_STAFF, thêm vào branch | 1. Register + login CS_STAFF<br>2. `GET/PUT /settings` | 403, message `Chỉ Chủ cơ sở hoặc Quản lý chi nhánh...` | 403 `FORBIDDEN` đúng message DENIED (GET và PUT) | **PASS** | `final_run.log` | — |
| **TC-10** | Tích hợp | Tạo góp ý urgent -> cảnh báo xuất hiện có gửi/thất bại | Có `RESPONSE_ID`, bật settings, SMS chưa cấu hình | 1. PUT bật SMS + SĐT<br>2. `POST /api/v1/feedbacks` với `urgentCallback:true`, SĐT khách, consent<br>3. `GET /urgent-alerts?openOnly=false&days=7` | Alert có `sentCount + failedCount > 0`, có `errors`/phone | Alert có `failedCount:1`, `errors:"Chưa cấu hình nhà cung cấp SMS..."`; `customerPhone:"0905050600"` | **PASS** | `final_run.log` | — |
| **TC-11** | Chức năng | ACK cảnh báo -> 204 và readback `acknowledgedAt` | Có alert urgent chưa xử lý | 1. Tạo góp ý urgent<br>2. `POST .../{feedbackId}/acknowledge`<br>3. GET list | 204; `acknowledgedAt != null`, `acknowledgedBy` tên quản lý | 502 `UPSTREAM_ERROR: Không kết nối được cơ sở dữ liệu...` | **FAIL** | `TC-11_FAIL.txt`, `BUG-399-01-ACK-502.txt` | `BUG-399-01` |
| **TC-12** | Privacy | SĐT khách: notification nhận đã mask, danh sách dùng SĐT thật để gọi | Alert urgent có SĐT + consent | 1. Tạo góp ý urgent có SĐT/consent<br>2. Xem alert và notification | Notification `recipient` mask (`090****567`); danh sách có SĐT để bấm gọi (theo thiết kế) | `notifications.recipient` mask; API alert trả `customerPhone` thật (để "Gọi khách") | **PASS** | `final_run.log`, `TC-09.png` | — |

Sau test, cấu hình được khôi phục: `enabled:false`, `phones:[]`, `smsFlash:true` (PUT 200).
TC-10/TC-11 tạo 2 góp ý urgent QA (`8d4ac400-...`, `e11eea0a-...`) trên responseId test; đây là dữ liệu QA, không phải dữ liệu khách thật.

---

## 2. Bảng tổng hợp kết quả

- **Tổng số Test Case:** `12`
- **PASS:** `10` (`83.3%`)
- **FAIL:** `2` (`16.7%`)
- **BLOCKED:** `0` (`0%`)
- **SKIP:** `0` (`0%`)
- **Bug app thật:** `2` (BUG-399-01, BUG-399-02)

Ghi chú: TC-03/TC-11 FAIL là lỗi app/API thật, không phải lỗi script. Các test còn lại PASS, gồm cả API-verified và một số màn hình render được (TC-01/TC-12). Flutter UI canvas shadow DOM chưa cho tự động click dialog; TC-03/TC-04/TC-05..TC-09 kiểm thử API tương đương hành vi dialog, nên không BLOCKED.

---

## 3. Danh sách Bug phát hiện

| Bug ID | Việc | Mức | File/line | Repro | Bằng chứng | Trạng thái |
|:---|:---|:---|:---|:---|:---|:---|
| `BUG-399-01` | `POST .../{feedbackId}/acknowledge` trả 502 UPSTREAM_ERROR, không lưu URGENT_ACK; cảnh báo vẫn open | High | `UrgentAlertService.java:283-300` (dòng 297 `status="DELIVERED"`, dòng 299 insert) | Tạo alert urgent, POST acknowledge với note | `TC-11_FAIL.txt`, `BUG-399-01-ACK-502.txt`, error-context | Open; chưa tạo Jira Bug theo yêu cầu |
| `BUG-399-02` | `PUT /urgent-alerts/settings` yêu cầu đủ 8 field, kể cả `smsConfigured`/`voiceConfigured` read-only; 6 field editable -> 400 chung | Medium | `UrgentAlertController.java:59-63`, `UrgentAlertService.java:60-61`, `GlobalExceptionHandler.java:82-99` | PUT 6 field editable | `TC-03_FAIL.txt`, `BUG-399-02-6FIELD-400.txt`, error-context | Open; chưa tạo Jira Bug theo yêu cầu |

Không tạo Bug Jira theo yêu cầu. Nếu được duyệt, đề xuất tạo Bug trên `SCRUM-288` (dev) với mô tả/ảnh/repo link ở trên.

---

## 4. Comment mẫu dán lên Jira (SCRUM-399)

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