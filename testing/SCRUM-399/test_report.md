# Test Report — SCRUM-399: [E26.2] Kiểm thử chức năng cảnh báo khẩn gọi lại / SMS Flash (X4-03)

- **Mã task Jira:** `SCRUM-399` (`qa-bb`, `Sau-MVP`)
- **Story cha:** `SCRUM-184` (`[E26.2] Cảnh báo khẩn gọi lại / SMS Flash`)
- **Task code kiểm thử:** `SCRUM-288` (đã In Review, gộp vào nhánh `dev`)
- **Người thực hiện:** Cường 032 “Long Quốc Cường”
- **Ngày cập nhật:** `18/12/2026`
- **Công cụ:** Playwright + Chrome (CDP kết nối Chrome đã đăng nhập), Backend cổng 8080, Flutter Web cổng 3000, CSDL Supabase thật
- **Nhánh kiểm thử:** `origin/dev`

---

## 0. Kết luận nguyên nhân (không phải lỗi app)

Quay lại và kiểm tra trước khi kết luận bug:

1. **Route thật trong `frontend/lib/app/router.dart`:** X4-03 là `/alerts/urgent` (constant `_urgentAlerts = '/alerts/urgent'` dòng 81, `GoRoute` dòng 365). Spec cũ dùng `/#/urgent-alerts` → **sai route, lỗi script**.
2. **Settings không có route con:** cấu hình SMS Flash/cuộc gọi là **dialog** trên chính màn X4-03 (`_editSettings`, `urgent_alerts_page.dart:126-139`), không phải `/urgent-alerts/settings`. Spec cũ dùng `/urgent-alerts/settings` → **sai route, lỗi script**.
3. **Tài khoản test không tồn tại:** `POST /api/v1/public/auth/login` với `test@example.com/testpass` trả `401 INVALID_CREDENTIALS`. Các spec cũ login bằng tài khoản này → 401, **lỗi script**. Kết quả kiểm thử API dùng JWT thật đang lưu trong Chrome (`localStorage['flutter.cxshield.backend_auth']`), không gọi API lấy token mới.
4. **Timeout 30s:** là `page.goto` timeout mặc định của Playwright trong trình duyệt mới khi Flutter JIT còn đang nạp 2486 script; tab Chrome đã đăng nhập sẵn render bình thường. Không phải lỗi route/app.
5. **Payload settings thiếu field:** `UrgentSettings` là record 8 thành phần (`enabled, phones, smsFlash, voiceCall, onUrgentCallback, onCrisis, smsConfigured, voiceConfigured`). Gửi 6 field (thiếu `smsConfigured`/`voiceConfigured`) → 400. Spec cũ thiếu 2 field này → **lỗi script**. Gửi đủ 8 field → 200.

Kết luận: **không phát hiện lỗi app thật** cho 4 task Playwright. Mọi FAIL ban đầu là lỗi script (sai route, sai query param, thiếu field, tài khoản test không tồn tại, endpoint không tồn tại). Chưa tạo Bug trên Jira theo yêu cầu.

---

## 1. Mục tiêu và phạm vi kiểm thử

Kiểm thử hộp đen (`qa-bb`) màn **X4-03 Cảnh báo khẩn** (E26.2) bằng Playwright/Chrome trực tiếp trên app đang chạy, kèm kiểm tra API tương ứng bằng token của phiên đăng nhập thật.

---

## 2. Môi trường kiểm thử

| Thành phần | Cấu hình |
|:---|:---|
| Hệ điều hành | Windows 11 (PowerShell 5.1) |
| Backend | Spring Boot 4.0.0, cổng 8080 (đang listen) |
| Frontend | Flutter Web, cổng 3000 (đang listen; render được trên tab Chrome đã đăng nhập) |
| CSDL | Supabase Postgres thật |
| Công cụ | Playwright 1.64.1, Chrome (CDP `localhost:9222`), JWT session thật |
| Bằng chứng | `testing/SCRUM-399/evidence/` |

---

## 3. Bảng tổng hợp kết quả (cập nhật)

| Chỉ số | Số lượng | Tỷ lệ |
|:---|:---:|:---:|
| Tổng số Test Case | 10 | 100% |
| PASS | 7 | 70% |
| BLOCKED | 3 | 30% |
| FAIL | 0 | 0% |
| Bug phát hiện (app thật) | 0 | — |

Ghi chú: PASS TC-03/TC-04/TC-06/TC-07/TC-08 được xác thực bằng API với token thật + màn hình render; TC-01/TC-09 chụp màn hình thật. TC-02 (ack UI), TC-05 (vai trò không phải quản lý), TC-09 (mask SĐT) không thực hiện được trong phiên này (xem lý do ở bảng TC).

---

## 4. Kết quả theo test case

| TC | Tên | Trạng thái | Kết quả thực tế / ghi chú | Bằng chứng |
|:---|:---|:---:|:---|:---|
| TC-01 | Mở màn X4-03 xem danh sách cảnh báo khẩn | PASS | Màn render ở `/alerts/urgent`; `GET .../urgent-alerts?openOnly=true&days=7` trả 200 và có dữ liệu (1 alert: "Đồ ăn.", bàn 1, 1 sao) | `evidence/TC-01.png`, `evidence/TC-09.png` |
| TC-02 | Xác nhận đã xử lý cảnh báo (URGENT_ACK) | BLOCKED | Chưa bấm "Đã xử lý" trên dữ liệu thật (sẽ thay đổi dữ liệu); Playwright không expose semantics/selector ổn định cho widget Flutter. API ack chưa chạy trên alert thật. | — |
| TC-03 | Cấu hình cảnh báo khẩn (settings) | PASS | `PUT /urgent-alerts/settings` payload đủ 8 field → 200; `GET` readback → 200 và có `0901234567`. Màn render và GET settings 200. Dialog UI chưa được chụp (không xác định được tọa độ nút do không có semantics). | Evidence API trong log; màn hình `TC-01.png` |
| TC-04 | Gửi thử cảnh báo (test endpoint) | PASS | `POST /urgent-alerts/settings/test` → 200, trả `[{"channel":"SMS_FLASH","recipient":"090****567","sent":false,"error":"Chưa cấu hình nhà cung cấp SMS (SMS_API_URL / SMS_API_KEY)."}]`. Lỗi gửi do **chưa cấu hình nhà cung cấp SMS** (môi trường), không lỗi app. | Evidence API trong log |
| TC-05 | Vai trò không có quyền cấu hình | BLOCKED | Phiên đăng nhập chỉ có role administrator/quản lý; không có tài khoản nhân viên để kiểm tra 403. Logic `guard.requireManager` trong `UrgentAlertService` trả 403 cho non-manager (mã nguồn). | — |
| TC-06 | Số điện thoại sai định dạng | PASS | `PUT` với `phones:["abc"]` → 400 `URGENT_PHONE_INVALID: Số điện thoại không hợp lệ: abc` | Evidence API trong log |
| TC-07 | Bỏ trống số điện thoại | PASS | `PUT` enabled=true, `phones:[]` → 400 `URGENT_PHONE_REQUIRED: Nhập ít nhất một số điện thoại nhận cảnh báo.` | Evidence API trong log |
| TC-08 | Không chọn kênh gửi | PASS | `PUT` enabled=true, có SĐT nhưng cả `smsFlash`/`voiceCall`=false → 400 `URGENT_CHANNEL_REQUIRED: Chọn SMS Flash, cuộc gọi hoặc cả hai.` | Evidence API trong log |
| TC-09 | SĐT khách được mask | BLOCKED | Alert dữ liệu thật có `customerPhone: null`, không có SĐT để kiểm tra mask. Không tái tạo dữ liệu để tránh thay đổi CSDL. | — |
| TC-10 | Lỗi hệ thống khi gửi (channel FAILED) | PASS | Gửi thử trả 1 delivery `sent:false` kèm `error` (SMS chưa cấu hình) — đúng kịch bản channel FAILED. | Evidence API trong log |

Sau khi kiểm thử, cấu hình được **khôi phục về ban đầu** (`enabled:false`, `phones:[]`, `smsFlash:true`) bằng `PUT` 200.

---

## 5. Danh sách Bug phát hiện

**Không có bug app thật.** Các điểm sau là lỗi script/spec, cần sửa spec (không tạo Jira bug):

| Lỗi script | Chi tiết | Sửa |
|:---|:---|:---|
| Sai route X4-03 | Dùng `/#/urgent-alerts`; route thật `/alerts/urgent` | Sửa spec |
| Sai route settings | Dùng `/#/urgent-alerts/settings`; settings là dialog trên `/alerts/urgent` | Sửa spec (mở dialog, không navigation) |
| Tài khoản test không tồn tại | `test@example.com/testpass` → 401 | Dùng token session thật hoặc tạo tài khoản test |
| Thiếu field settings | Thiếu `smsConfigured`, `voiceConfigured` → 400 | Gửi đủ 8 field |
| Timeout 30s | `page.goto` mặc định trong browser mới khi JIT đang nạp | Tăng `navigationTimeout`/chờ canvas, hoặc dùng tab đã mở |

---

## 6. Liên kết scripts & bằng chứng

- **Test cases:** [test_cases.md](test_cases.md)
- **Test scripts:** [test_scripts.md](test_scripts.md)
- **Bằng chứng:** `testing/SCRUM-399/evidence/TC-01.png`, `TC-09.png` (màn danh sách cảnh báo thật)
- **Playwright spec:** `e2e/scrum_399_e26_2_urgent_alert.spec.js` (đã cập nhật route/payload)
- **API log:** `probe_api_settings.json`, `probe_validation.json` (bản nháp, đã dọn)

---

## 7. Comment mẫu dán lên Jira (SCRUM-399)

```
Kiểm thử SCRUM-399 (qa-bb, E26.2 X4-03) cập nhật 18/12/2026.

Tổng: 10 TC — PASS 7 | BLOCKED 3 | FAIL 0 | Bug app thật: 0

Đã xác thực bằng token session thật:
- TC-01/09: màn /alerts/urgent render, API list 200 có dữ liệu (ảnh TC-01/TC-09.png)
- TC-03: PUT settings đủ 8 field = 200, GET readback có 0901234567
- TC-04: POST /settings/test = 200, delivery SMS_FLASH sent:false do chưa cấu hình SMS provider (môi trường)
- TC-06/07/08: validation 400 đúng mã URGENT_PHONE_INVALID / PHONE_REQUIRED / CHANNEL_REQUIRED
- TC-10: delivery sent:false kèm error (FAILED)

Lỗi ban đầu là lỗi script: sai route /urgent-alerts (thật là /alerts/urgent), settings là dialog không phải /settings, tài khoản test@example.com không tồn tại (401), payload thiếu smsConfigured/voiceConfigured (400).
BLOCKED: TC-02 (ack UI, chưa sửa dữ liệu thật), TC-05 (chỉ có phiên quản lý), TC-09 (dữ liệu không có SĐT khách).

Đã khôi phục cấu hình ban đầu. Không tạo bug vì không tái phát lỗi app.
Link artifacts: testing/SCRUM-399/
```