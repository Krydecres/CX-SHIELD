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
| Deep link `/complaints/<id>` đi qua nguyên vẹn | ✅ |

## 1. Ba thứ còn phải làm trên máy bạn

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
4. Trên máy tính, tạo một thông báo mới:

```bash
cd backend
URL=$(grep "^SUPABASE_URL=" .env | cut -d= -f2-)
SRK=$(grep "^SUPABASE_SERVICE_ROLE_KEY=" .env | cut -d= -f2-)
BIZ=84aff84d-575a-453a-990a-8a69694fc1db
UID=$(curl -s -H "apikey: $SRK" -H "Authorization: Bearer $SRK" \
  "$URL/rest/v1/memberships?select=user_id&business_id=eq.$BIZ&status=eq.ACTIVE&limit=1" \
  | grep -o '"user_id":"[^"]*"' | cut -d'"' -f4)

curl -s -X POST "$URL/rest/v1/push_notifications" \
  -H "apikey: $SRK" -H "Authorization: Bearer $SRK" \
  -H "Content-Type: application/json" \
  -d "[{\"business_id\":\"$BIZ\",\"user_id\":\"$UID\",\"category\":\"COMPLAINT\",
        \"priority\":\"URGENT\",\"title\":\"Khiếu nại mới cần xử lý\",
        \"body\":\"Khách báo ly cà phê bị chua\",
        \"deep_link\":\"/complaints/11111111-2222-3333-4444-555555555555\",
        \"source_type\":\"complaint\"}]"
```

5. Trong vòng **60 giây**, điện thoại phải sáng lên và rung, hiện banner
   "Khiếu nại mới cần xử lý".
6. **Bấm vào banner** → app mở thẳng hồ sơ khiếu nại.

Bước 5 chậm tối đa 60 giây vì `PushDeliveryJob` quét hàng đợi mỗi phút một lần
(`@Scheduled(fixedDelay = 60_000)`). Đây là chủ ý: gom thông báo để không bắn
từng cái một.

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

3. **Lỗi hay gặp:**
   - `404 token không còn hiệu lực` → token cũ, app phải đăng ký lại. Gỡ app cài lại.
   - `401` → service account sai/hết hạn. Kiểm `backend/firebase-service-account.json`.
   - Không có gì trong log → backend chưa bật FCM. Tìm dòng `Đã bật đẩy thông báo
     qua FCM` lúc khởi động.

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
