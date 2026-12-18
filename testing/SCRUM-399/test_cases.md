# Test Cases — SCRUM-399: [E26.2] Kiểm thử chức năng cảnh báo khẩn gọi lại / SMS Flash (X4-03)

- **Jira Ticket:** `SCRUM-399` (Nhãn: `qa-bb`, `Sau-MVP`)
- **Story cha:** `SCRUM-184` (`[E26.2] Cảnh báo khẩn gọi lại / SMS Flash`)
- **Task code đối ứng:** `SCRUM-288` (đã In Review, gộp vào nhánh `dev`)
- **Người thực hiện:** Cường 032 “Long Quốc Cường”
- **Công cụ:** Playwright + Chrome (CDP tab đã đăng nhập), backend `http://localhost:8080`, Flutter Web `http://localhost:3000`, CSDL Supabase thật
- **Thư mục bằng chứng:** `testing/SCRUM-399/evidence/`

---

## 0. Đường dẫn và tài khoản thật (kiểm tra trước khi test)

- Route X4-03 trong `frontend/lib/app/router.dart`: `/alerts/urgent` (không phải `/urgent-alerts`).
- Cấu hình SMS Flash/cuộc gọi là **dialog** trên màn X4-03 (`urgent_alerts_page.dart:126-139`), **không có** `/settings` con.
- Tài khoản `test@example.com/testpass` **không tồn tại** (login 401). Kết quả API dùng JWT thật trong `localStorage['flutter.cxshield.backend_auth']` của tab Chrome đã đăng nhập.
- Payload settings phải đủ 8 field của record `UrgentSettings` (bao gồm `smsConfigured`, `voiceConfigured`).

---

## 1. Bảng Test Cases chi tiết

| ID | Nhóm | Tên test case | Điều kiện đầu vào | Các bước | Kết quả mong đợi | Kết quả thực tế | Trạng thái | Bằng chứng | Bug ID |
|:---|:---|:---|:---|:---|:---|:---|:---:|:---|:---|
| **TC-01** | Chức năng | Mở màn X4-03 xem danh sách cảnh báo khẩn | Đăng nhập quản lý, web 3000, backend 8080 | 1. Mở `http://localhost:3000/#/alerts/urgent`<br>2. Xem danh sách<br>3. Kiểm tra cột dữ liệu | Danh sách cảnh báo của chi nhánh; URL đúng | Render màn hình; `GET .../urgent-alerts?openOnly=true&days=7` = 200, có 1 alert ("Đồ ăn.", bàn 1, 1 sao) | **PASS** | `evidence/TC-01.png`, `TC-09.png` | — |
| **TC-02** | Chức năng | Xác nhận đã xử lý cảnh báo (URGENT_ACK) | Có cảnh báo chưa xử lý | 1. Bấm "Đã xử lý"<br>2. Nhập ghi chú<br>3. Xác nhận | Chuyển sang "Đã xử lý", ghi `URGENT_ACK` | Chưa bấm trên dữ liệu thật (tránh thay đổi CSDL); Playwright không expose selector ổn định cho widget Flutter | **BLOCKED** | — | — |
| **TC-03** | Chức năng | Cấu hình cảnh báo khẩn (settings) | Vai trò quản lý | 1. Mở dialog "SMS Flash & cuộc gọi"<br>2. Nhập 0901234567, bật SMS Flash<br>3. Lưu<br>4. Đọc lại | Lưu thành công, đọc lại đúng số | API: PUT đủ 8 field = 200; GET readback = 200 có `0901234567`. Dialog UI chưa chụp (không có semantics/tọa độ) | **PASS** (API-verified) | Evidence API | — |
| **TC-04** | Chức năng | Gửi thử cảnh báo (test endpoint) | Đã cấu hình ít nhất 1 SĐT | 1. Bấm "Gửi thử"<br>2. Kiểm tra kết quả | Trả danh sách gửi thử SENT/FAILED | `POST /settings/test` = 200; SMS_FLASH `sent:false`, error "Chưa cấu hình nhà cung cấp SMS" (môi trường) | **PASS** | Evidence API | — |
| **TC-05** | Chức năng | Vai trò không có quyền cấu hình | Đăng nhập nhân viên (non-manager) | 1. Mở X4-03<br>2. Thử cấu hình | Ẩn/chặn cấu hình, API 403 | Phiên chỉ là administrator/quản lý; không có tài khoản nhân viên. Code `guard.requireManager` trả 403 | **BLOCKED** | — | — |
| **TC-06** | Chức năng | Số điện thoại sai định dạng | Vai trò quản lý | 1. Mở cấu hình<br>2. Nhập "abc"<br>3. Lưu | Lỗi "Số điện thoại không hợp lệ", không lưu | `PUT` phones=["abc"] = 400 `URGENT_PHONE_INVALID` | **PASS** | Evidence API | — |
| **TC-07** | Chức năng | Bỏ trống số điện thoại | Vai trò quản lý | 1. Mở cấu hình<br>2. Bật cảnh báo, bỏ SĐT<br>3. Lưu | Lỗi "Nhập ít nhất một số điện thoại" | `PUT` enabled=true, phones=[] = 400 `URGENT_PHONE_REQUIRED` | **PASS** | Evidence API | — |
| **TC-08** | Chức năng | Không chọn kênh gửi | Vai trò quản lý | 1. Mở cấu hình<br>2. Có SĐT, tắt SMS và gọi<br>3. Lưu | Lỗi "Chọn SMS Flash, cuộc gọi hoặc cả hai" | `PUT` cả hai kênh=false = 400 `URGENT_CHANNEL_REQUIRED` | **PASS** | Evidence API | — |
| **TC-09** | Chức năng | SĐT khách được mask | Có cảnh báo có SĐT khách | 1. Mở danh sách<br>2. Kiểm tra cột SĐT | SĐT hiển thị mask (090****567) | Alert thật có `customerPhone: null`; không có dữ liệu có SĐT để kiểm tra | **BLOCKED** | — | — |
| **TC-10** | Chức năng | Lỗi gửi cảnh báo (channel FAILED) | Cấu hình nhưng nhà cung cấp lỗi | 1. Gửi thử/gửi khẩn<br>2. Kiểm tra trạng thái | Cảnh báo vẫn tạo; gửi FAILED; có error | `POST /settings/test` = 200, delivery `sent:false` + error SMS chưa cấu hình (FAILED) | **PASS** | Evidence API | — |

Sau test, cấu hình được khôi phục: `enabled:false`, `phones:[]`, `smsFlash:true` (PUT 200).

---

## 2. Bảng tổng hợp kết quả

- **Tổng số Test Case:** `10`
- **PASS:** `7` (`70%`)
- **BLOCKED:** `3` (`30%`)
- **FAIL:** `0` (`0%`)
- **Bug app thật:** `0`

---

## 3. Danh sách Bug phát hiện

**Không có bug app thật.** Lỗi nghiêm túc chỉ đến từ spec:

| Lỗi script | Chi tiết | Cách sửa |
|:---|:---|:---|
| Sai route | `/urgent-alerts` → `/alerts/urgent` | Sửa spec |
| Settings là route con | `/urgent-alerts/settings` không tồn tại; settings là dialog | Mở dialog trên `/alerts/urgent` |
| Tài khoản test không tồn tại | `test@example.com` → 401 | Dùng token session thật hoặc tạo tài khoản |
| Thiếu field payload | Thiếu `smsConfigured`/`voiceConfigured` → 400 | Gửi đủ 8 field |
| Timeout 30s | `page.goto` mặc định khi JIT còn nạp | Tăng timeout/đợi canvas hoặc dùng tab đã mở |

Không tạo Jira bug theo yêu cầu.

---

## 4. Comment mẫu dán lên Jira (SCRUM-399)

```
Kiểm thử SCRUM-399 (qa-bb, E26.2 X4-03) cập nhật 18/12/2026.

Tổng: 10 TC — PASS 7 | BLOCKED 3 | FAIL 0 | Bug app thật: 0

- TC-01/09: /alerts/urgent render, API list 200 có dữ liệu (ảnh TC-01/TC-09.png)
- TC-03: PUT settings đủ 8 field = 200, readback có 0901234567
- TC-04: POST /settings/test = 200, SMS_FLASH sent:false do chưa cấu hình provider (môi trường)
- TC-06/07/08: 400 đúng mã URGENT_PHONE_INVALID / PHONE_REQUIRED / CHANNEL_REQUIRED
- TC-10: delivery sent:false kèm error (FAILED)

Lỗi ban đầu là script: sai route, settings là dialog, test@example.com không tồn tại (401), payload thiếu 2 field (400).
BLOCKED: TC-02 (ack UI, chưa sửa dữ liệu thật), TC-05 (chỉ phiên quản lý), TC-09 (không có SĐT khách trong dữ liệu).

Đã khôi phục cấu hình ban đầu. Không tạo bug vì không tái phát lỗi app.
Link artifacts: testing/SCRUM-399/
```