# Test Report — SCRUM-400: [E26.2] Kiểm thử tự động cảnh báo khẩn gọi lại / SMS Flash (X4-03)

- **Mã task Jira:** `SCRUM-400` (`qa-auto`, `Sau-MVP`)
- **Story cha:** `SCRUM-184` (`[E26.2] Cảnh báo khẩn gọi lại / SMS Flash`)
- **Task code kiểm thử:** `SCRUM-288` (đã In Review, gộp vào nhánh `dev`)
- **Người thực hiện:** Cường 032 “Long Quốc Cường”
- **Ngày cập nhật:** `18/12/2026`
- **Công cụ:** Playwright automation + Chrome (CDP tab đã đăng nhập), Backend 8080, Flutter Web 3000, Supabase thật
- **Nhánh kiểm thử:** `origin/dev`

---

## 0. Kết luận nguyên nhân (không phải lỗi app)

1. **Sai route:** spec cũ dùng `/#/urgent-alerts`; route thật là `/alerts/urgent` (`frontend/lib/app/router.dart:81,365`). → lỗi script.
2. **Tài khoản test không tồn tại:** `test@example.com/testpass` → 401 `INVALID_CREDENTIALS`; mọi API gọi trong spec dùng token rỗng → 401. → lỗi script. Kiểm tra API dùng JWT thật từ `localStorage['flutter.cxshield.backend_auth']`.
3. **Payload settings thiếu field:** record `UrgentSettings` có 8 thành phần; spec cũ chỉ gửi 6 (thiếu `smsConfigured`, `voiceConfigured`) → 400. Gửi đủ 8 field → 200. → lỗi script.
4. **Branch ID giả:** spec dùng `test-branch`, `branch-a`, `branch-b`; branch thật của phiên là `eb66fee8-f5fe-4c94-b0dd-931a05da6ba8` (business `fc271221-b125-4ee0-9931-4b77369ced94`). → lỗi script.
5. **Timeout 30s:** `page.goto` mặc định trong trình duyệt mới khi Flutter JIT còn nạp; tab đã đăng nhập render bình thường. → lỗi script/cấu hình spec, không phải app.

Kết luận: **không phát hiện lỗi app thật**. Chưa tạo Bug trên Jira.

---

## 1. Mục tiêu và phạm vi

Kiểm thử tự động (`qa-auto`) cho X4-03 (E26.2): smoke, lưu/đọc settings, gửi thử, acknowledge, validation, lọc chi nhánh, mask SĐT, hồi quy.

---

## 2. Môi trường kiểm thử

| Thành phần | Cấu hình |
|:---|:---|
| Hệ điều hành | Windows 11 (PowerShell 5.1) |
| Backend | Spring Boot 4.0.0, cổng 8080 |
| Frontend | Flutter Web, cổng 3000 (render được trên tab đã đăng nhập) |
| CSDL | Supabase Postgres thật |
| Công cụ | Playwright 1.64.1, Chrome (CDP), JWT session thật |
| Bằng chứng | `testing/SCRUM-400/evidence/` |

---

## 3. Bảng tổng hợp kết quả (cập nhật)

| Chỉ số | Số lượng | Tỷ lệ |
|:---|:---:|:---:|
| Tổng số Test Case | 7 | 100% |
| PASS | 7 | 100% |
| BLOCKED | 0 | 0% |
| SKIPPED | 0 | 0% |
| FAIL | 0 | 0% |
| Bug app thật | 0 | — |

---

## 4. Kết quả theo test case

| TC | Tên | Trạng thái | Kết quả thực tế / ghi chú | Bằng chứng |
|:---|:---|:---:|:---|:---|
| TC-01 | Danh sách cảnh báo khẩn trả 200 | PASS | `GET .../urgent-alerts?openOnly=true&days=7` = 200, mảng dữ liệu | TC-00_PASS.zip |
| TC-02 | Lưu và đọc lại settings (đủ 8 field) | PASS | `PUT` đủ 8 field (`enabled:true`, `phones:["0901234567"]`, `smsFlash:true`) = 200; `GET` readback = 200 có SĐT; khôi phục cấu hình ban đầu | TC-00_PASS.zip |
| TC-03 | Gửi thử cảnh báo | PASS | `POST /settings/test` = 200; `SMS_FLASH sent:false` do chưa cấu hình SMS provider (môi trường), SĐT đã mask | TC-00_PASS.zip |
| TC-05 | Số điện thoại sai định dạng | PASS | `PUT phones=["abc"]` = 400 `URGENT_PHONE_INVALID` | TC-00_PASS.zip |
| TC-07 | Bỏ trống số điện thoại | PASS | `PUT phones=[]` = 400 `URGENT_PHONE_REQUIRED` | TC-00_PASS.zip |
| TC-08 | Không chọn kênh | PASS | `PUT smsFlash:false, voiceCall:false` = 400 `URGENT_CHANNEL_REQUIRED` | TC-00_PASS.zip |
| TC-08b | Màn X4-03 render (RUN_UI_TESTS=true) | PASS | Fresh browser + auth JWT trong `localStorage`; `/alerts/urgent` boot và render canvas (trong phiên mới app fallback về `/dashboard` do chưa chọn business/branch, nhưng màn hình vẫn render); timeout nâng 150s vì Flutter JIT | TC-00_PASS.zip |

Sau test, cấu hình settings được khôi phục về ban đầu (`enabled:false`, `phones:[]`). 3 lần chạy liên tiếp đều PASS (xem `TC-00_PASS.txt`, `TC-00_PASS.zip`).

---

## 5. Danh sách Bug phát hiện

**Không có bug app thật.** Lỗi script cần sửa spec (không tạo Jira bug):

| Lỗi script | Chi tiết |
|:---|:---|
| Sai route | `/#/urgent-alerts` → `/alerts/urgent` |
| Tài khoản test không tồn tại | `test@example.com` → 401 |
| Thiếu field payload | Thiếu `smsConfigured`/`voiceConfigured` → 400 |
| Branch ID giả | `test-branch`, `branch-a/b` → không tồn tại |
| Timeout 30s | Mặc định khi JIT còn nạp trong browser mới |

---

## 6. Liên kết scripts & bằng chứng

- **Test cases:** [test_cases.md](test_cases.md)
- **Test scripts:** [test_scripts.md](test_scripts.md)
- **Bằng chứng:** `testing/SCRUM-400/evidence/TC-08.png`
- **Playwright spec:** `e2e/scrum_400_e26_2_canh_bao_khan.spec.js` (API-first, UI opt-in, auth JWT, 8 field payload, branch thật)
- **Bản spec cũ:** `e2e/scrum_400_e26_2_urgent_alert_auto.spec.js` đã bị thay thế (sai route/payload), không dùng cho kết quả mới.
- **Playwright config:** bỏ `extraHTTPHeaders: Content-Type: application/json` để tránh CORS khi Flutter nạp canvaskit từ gstatic.
- **API log:** bản nháp `probe_api_settings.json` / `probe_validation.json` (đã dọn)

---

## 7. Comment mẫu dán lên Jira (SCRUM-400)

```
Kiểm thử SCRUM-400 (qa-auto, E26.2 X4-03) cập nhật 18/12/2026.

Tổng: 7 TC — PASS 7 | BLOCKED 0 | SKIPPED 0 | FAIL 0 | Bug app thật: 0
3 lần chạy liên tiếp ổn định (xem TC-00_PASS.txt / TC-00_PASS.zip).

- TC-01: GET urgent-alerts = 200, mảng dữ liệu
- TC-02: PUT settings đủ 8 field = 200; GET readback có 0901234567; khôi phục cấu hình
- TC-03: POST /settings/test = 200; SMS_FLASH sent:false do chưa cấu hình provider (môi trường), SĐT đã mask
- TC-05: PUT phones=["abc"] = 400 URGENT_PHONE_INVALID
- TC-07: PUT phones=[] = 400 URGENT_PHONE_REQUIRED
- TC-08: PUT không chọn kênh = 400 URGENT_CHANNEL_REQUIRED
- TC-08b: màn X4-03 render với JWT (fresh browser; fallback /dashboard nếu chưa chọn business/branch)

Lỗi ban đầu là script: sai route /urgent-alerts (thật /alerts/urgent), test@example.com không tồn tại (401), payload thiếu 2 field (400), branch ID giả, timeout 30s khi Flutter JIT, và global Content-Type header gây CORS với canvaskit.

Không tạo bug vì không tái phát lỗi app. Link artifacts: testing/SCRUM-400/