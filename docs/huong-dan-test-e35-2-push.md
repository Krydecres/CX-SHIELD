# E35.2 (X6-01) — Hướng dẫn thử thông báo đẩy

Tài liệu này trả lời đúng câu hỏi: *làm sao thấy thông báo nổi lên như tin nhắn thật khi
điện thoại đang nghỉ, và bấm vào thì mở đúng hồ sơ khiếu nại.*

---

## 0. Phần đã xong (không cần làm gì)

| Hạng mục | Trạng thái |
|---|---|
| Bảng `push_notifications` trên Supabase | ✅ đã có (REST trả 200) |
| Service account Firebase ở backend | ✅ `Đã bật đẩy thông báo qua FCM cho project cx-shield-ceaca` |
| `pushEnabled` trong hộp thư | ✅ trả `true` |
| Hộp thư, đếm chưa đọc, đánh dấu đã đọc | ✅ đã kiểm bằng tài khoản thật |
| Xoá một thông báo (xoá mềm, không tự "sống lại") | ✅ |
| Deep link `/complaints/<id>` đi qua nguyên vẹn | ✅ |

## 1. Ba thứ còn phải làm trên máy bạn

### 1.0 Chạy migration xoá một thông báo (một lần)

Mở Supabase → SQL Editor → dán toàn bộ `database/n6_e35_2_delete_notification.sql` → Run.
File chỉ thêm cột `deleted_at` vào đúng bảng `push_notifications` của E35.2 và chỉnh
hai index partial; không đụng bảng `notifications` của Người 4 hay module của ai khác.

> Chưa chạy file này thì nút xoá sẽ báo lỗi cột không tồn tại. Còn nếu chạy
> `n6_e35_2_push_notifications.sql` trên một cơ sở dữ liệu mới, nó đã gồm cột này.

### 1.1 Nạp dữ liệu demo (một lần)

Mở Supabase → SQL Editor → dán toàn bộ `database/seed_e35_2_demo.sql` → Run.
File này tạo 2 thông báo cho **mọi thành viên đang hoạt động** của cơ sở
`Coffee Say Trí Nhớ`: một KHẨN, một THƯỜNG. Chạy lại không bị trùng.

> Đổi cơ sở: sửa `v_biz` ở đầu khối `DO`.

### 1.2 Cài app lên điện thoại

File APK: `frontend/build/app/outputs/flutter-apk/app-debug.apk`

Điện thoại phải **cùng mạng Wi-Fi** với máy tính (`192.168.10.100`).

### 1.3 Cho phép thông báo

Lần đầu mở app, Android 13+ sẽ hỏi quyền. **Bấm Cho phép.** Nếu lỡ bấm chặn:
Cài đặt → Ứng dụng → CX-SHIELD → Thông báo → bật lại.

### 1.4 Đăng nhập Google trên điện thoại

Nếu bấm "tiếp tục với Google" mà thấy **"localhost refused to connect"**: đó là
lỗi cấu hình, không phải lỗi mạng.

Nguyên nhân: app phải nói cho Supabase biết quay về đâu sau khi xác thực. Trên
điện thoại không có `localhost`, nên app dùng scheme riêng:

```
com.cxshield.app://login-callback
```

> Đừng dùng `com.cxshield.cx_shield://...`: dấu gạch dưới không hợp lệ trong
> scheme theo RFC 3986, Supabase sẽ báo "Please provide a valid URL".

**Bắt buộc khai báo trong Supabase** → Authentication → URL Configuration →
Redirect URLs → thêm đúng chuỗi trên → Save.

Thiếu bước này thì Supabase bỏ qua giá trị app gửi lên và vẫn quay về Site URL
(`http://localhost:3000`) → lặp lại đúng lỗi cũ.

> Trong lúc chờ, vẫn đăng nhập bằng **email/mật khẩu** được — thông báo đẩy
> không phụ thuộc vào Google.

---

## 2. Thử đúng kiểu "điện thoại đang nghỉ"

Đây là kịch bản bạn muốn xem, làm theo thứ tự:

1. Đăng nhập app bằng tài khoản thuộc cơ sở đã seed.
2. Vuốt lên để **thoát hẳn** app (đừng chỉ bấm Home — phải đóng app khỏi
   danh sách ứng dụng gần đây).
3. **Tắt màn hình**, để điện thoại nằm yên 1–2 phút.
4. Trên máy tính, tạo một thông báo mới.

**PowerShell** (dán cả khối, đúng như đang mở):

```powershell
cd D:\CX-SHIELD\backend
$cfg = @{}
foreach ($l in Get-Content .env) { if ($l -match '^\s*([A-Za-z0-9_.]+)\s*=\s*(.+)$') { $cfg[$matches[1]] = $matches[2].Trim() } }
$H = @{ apikey = $cfg['SUPABASE_SERVICE_ROLE_KEY']; Authorization = "Bearer $($cfg['SUPABASE_SERVICE_ROLE_KEY'])" }

$payload = @{
  business_id = '84aff84d-575a-453a-990a-8a69694fc1db'
  user_id     = '0e7dbc14-b402-4b86-960f-e78d4815c859'   # đổi thành user_id của bạn
  category    = 'COMPLAINT'
  priority    = 'URGENT'
  title       = 'Khieu nai moi can xu ly'
  body        = 'Khach bao ly ca phe bi chua'
  deep_link   = '/complaints/11111111-2222-3333-4444-555555555555'
  source_type = 'complaint'
}
$bytes = [System.Text.Encoding]::UTF8.GetBytes(($payload | ConvertTo-Json -Compress))
Invoke-RestMethod -Method Post -Uri "$($cfg['SUPABASE_URL'])/rest/v1/push_notifications" `
  -Headers ($H + @{ Prefer = 'return=representation' }) -UserAgent 'cx-shield-cli' `
  -Body $bytes -ContentType 'application/json' | Format-List id, created_at
```

> `-UserAgent 'cx-shield-cli'` là bắt buộc: mặc định `Invoke-RestMethod` gửi
> User-Agent giống trình duyệt và Supabase chặn với `Forbidden use of secret API
> key in browser`.

Lấy `user_id` của mình:

```powershell
Invoke-RestMethod "$($cfg['SUPABASE_URL'])/rest/v1/push_devices?select=user_id,push_token" -Headers $H -UserAgent 'cx-shield-cli' | Format-List
```

5. Trong vòng **60 giây**, điện thoại phải sáng lên và rung, hiện banner
   "Khiếu nại mới cần xử lý".
6. **Bấm vào banner** → app mở thẳng hồ sơ khiếu nại.

Bước 5 chậm tối đa 60 giây vì `PushDeliveryJob` quét hàng đợi mỗi phút một lần
(`@Scheduled(fixedDelay = 60_000)`). Đây là chủ ý: gom thông báo để không bắn
từng cái một.

### 2.1 Thử khi app **đang mở**

FCM có một quy tắc dễ gây hiểu lầm: app đang ở trước màn hình thì Android
**không** tự hiện banner, nó chỉ giao thông báo cho app. Vì vậy app phải tự dựng
banner bằng `flutter_local_notifications` — nếu không, nhân viên đang thao tác
trong app sẽ không biết có ca khẩn.

Kịch bản:

1. Mở app, đứng ở màn hình **Hôm nay** hoặc **Hộp thư**, đừng tắt màn hình.
2. Chạy lại lệnh ở bước 4.
3. Trong 60 giây banner phải trượt xuống ngay trên app đang mở.
4. Bấm banner → vẫn mở đúng hồ sơ khiếu nại, không bị mở lại app từ đầu.

Thông báo app tự dựng dùng lại đúng hai kênh `cx_urgent` / `cx_default`, nên âm
thanh, rung và mức ưu tiên giống hệt lúc app đã đóng.

> Điểm khác duy nhất: banner do app dựng sẽ dùng icon chuông riêng
> (`res/drawable-*/ic_notification.png`) thay vì icon ứng dụng — Android vẽ icon
> nhỏ bằng kênh alpha nên icon launcher sẽ thành một ô vuông trắng.

### 2.2 Thử nút xoá một thông báo

1. Vào **Thông báo** trong app, bấm biểu tượng thùng rác ở đúng một dòng.
2. Dòng đó biến mất, chuông giảm 1 nếu thông báo chưa đọc, và hiện "Đã xoá thông báo."
3. Đợi hơn 60 giây để `PushDeliveryJob` chạy vòng mới: thông báo đã xoá **không**
   xuất hiện lại, dù cảnh báo gốc vẫn nằm trong nhật ký của Người 4.

Xoá là **xoá mềm**: dòng vẫn nằm trong `push_notifications` với `deleted_at` có giá
trị, để unique index chặn mirror tạo lại cùng một sự cố. Bạn có thể kiểm tra:

```sql
select id, title, deleted_at from push_notifications
order by created_at desc limit 5;
```

Chỉ xoá được thông báo riêng của chính mình. Thông báo phát chung cho cả cơ sở
(`user_id IS NULL`) không xoá được từ hộp thư cá nhân vì nó thuộc về mọi thành viên.

---

## 3. Phân biệt hai kênh

Backend gửi vào hai kênh Android khác nhau, và điều này thay đổi cách máy xử lý:

| Kênh | Mức ưu tiên | Hành vi trên điện thoại |
|---|---|---|
| `cx_urgent` | `URGENT` | Sáng màn hình, rung, có âm thanh — kể cả khi đang im lặng |
| `cx_default` | `NORMAL` | Hiện banner, không đánh thức màn hình |

Kênh được tạo trong `MainActivity.kt`. Nếu đã cài app bản cũ rồi cài lại, kênh
vẫn giữ nguyên cấu hình cũ — gỡ app rồi cài lại nếu muốn cấu hình mới.

---

## 4. Giờ im lặng (quiet hours)

`PushNotificationService` đọc `notification_preferences` của từng người:

- `push_enabled = false` → không đẩy gì cả, thông báo vẫn nằm trong hộp thư.
- Trong giờ im lặng → chỉ `URGENT` mới xuyên qua; `NORMAL` để lại hộp thư.
- `min_priority` → lọc mức thấp hơn.

Muốn thử: sửa `quiet_hours_start` / `quiet_hours_end` trong bảng đó rồi tạo
một thông báo `NORMAL` — nó sẽ **không** nổi lên, nhưng vẫn có trong hộp thư.

---

## 5. Khi không thấy thông báo

Kiểm theo thứ tự:

1. **App đã lấy được token chưa?**
   ```sql
   select device_id, platform, fcm_token is not null as co_token, last_seen_at
   from push_devices order by last_seen_at desc limit 5;
   ```
   `co_token = false` → app chưa đăng ký được. Xem mục 5.1.

2. **Thông báo đã gửi chưa?**
   ```sql
   select id, priority, pushed_at, push_error from push_notifications
   order by created_at desc limit 5;
   ```
   `pushed_at` trống → job chưa chạy tới (chờ thêm 60 giây).
   `push_error` có chữ → lỗi FCM, đọc nội dung.
   - Lỗi mạng tạm (không có mã HTTP, 429, 5xx) **không** được coi là đã gửi:
     dòng vẫn nằm hàng đợi và được thử lại vòng sau, tối đa 10 phút.
   - Token chết (404) thì bị thu hồi ngay — đây là lỗi vĩnh viễn.

3. **Lỗi hay gặp:**
   - `404 token không còn hiệu lực` → token cũ, app phải đăng ký lại. Gỡ app cài lại.
   - `401` → service account sai/hết hạn. Kiểm `backend/firebase-service-account.json`.
   - Không có gì trong log → backend chưa bật FCM. Tìm dòng `Đã bật đẩy thông báo
     qua FCM` lúc khởi động.
   - App **đang mở** mà không có banner → thông báo do app tự dựng, nên kiểm
     quyền thông báo của app (Cài đặt → Ứng dụng → CX-SHIELD → Thông báo) và
     xem `flutter logs` có lỗi `invalid_icon` không (thiếu
     `res/drawable-*/ic_notification.png`).

### 5.1 App chưa đăng ký được token

Nguyên nhân thường gặp:

- Máy không có Google Play services (máy Trung Quốc nội địa, giả lập không kèm GMS).
- Thiếu `google-services.json` khi build → Gradle fail ngay, không tới bước này.
- Điện thoại chặn thông báo ở cấp hệ thống.

---

## 6. Build lại APK

```bash
cd frontend
flutter build apk --debug \
  --dart-define-from-file=config/app.json \
  --dart-define=API_BASE_URL=http://192.168.10.100:8080
```

Đổi IP nếu máy tính đổi mạng. Điện thoại và máy tính phải cùng một Wi-Fi.

Kết quả: `frontend/build/app/outputs/flutter-apk/app-debug.apk`

> Hai chỉnh trong `android/gradle.properties` đã sửa để lệnh trên chạy được trên
> máy 8 GB: hạ heap Gradle xuống 2 GB (8 GB cũ lớn hơn RAM thật nên trình biên
> dịch Dart chết vì hết bộ nhớ) và tắt cache tăng dần của Kotlin (project ở ổ D:
> còn pub cache ở ổ C:, Kotlin không tính được đường dẫn tương đối giữa hai ổ).

> Bản `--debug` cài trực tiếp qua cáp/APK là đủ để thử. Không cần Google Play.
> Chỉ khi phát hành cho khách thật mới cần lên Play và ký bản `--release`.
