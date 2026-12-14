# CX-SHIELD

Review Funnel: Flutter phụ trách giao diện; backend Spring Boot cung cấp REST API;
CSDL và xác thực dùng Supabase (PostgreSQL + Supabase Auth).

## Cấu trúc

```text
CX-SHIELD/
├── frontend/    Flutter: màn hình theo mã màn (lib/features/d3_01_auth, d3_02_onboarding, d3_05_google_place…)
├── backend/     Spring Boot: Java 21, Spring Web MVC, Spring Security (JWT Supabase), Maven Wrapper
└── database/    Script SQL cho Supabase
```

Chức năng đã có:

| Jira | User story | Màn hình | API |
| --- | --- | --- | --- |
| SCRUM-203 (E7.1) | Đăng ký / đăng nhập Email + Google, onboarding cơ sở | D3-01, D3-02, khung admin D3-00 | `GET /api/v1/me`, `POST /api/v1/onboarding`, `GET /api/v1/businesses/{id}/branches` |
| SCRUM-207 (E4.1) | Cấu hình Google Place ID theo chi nhánh | D3-05 | `GET/PUT /api/v1/branches/{id}/google-place`, `POST /api/v1/branches/{id}/google-place/verifications` |
| SCRUM-209 (E2.1) | Cài kênh cảnh báo Telegram / Zalo / Email, gửi thử, bật tắt | D4-01 | `GET /api/v1/branches/{id}/alert-channels`, `PUT .../alert-channels/{type}`, `POST .../alert-channels/{type}/tests` |
| SCRUM-210 (E2.2) | Gửi cảnh báo khi có góp ý dưới ngưỡng, lưu `notifications` | X4-02 | Chạy theo sự kiện góp ý mới, không có API riêng |
| SCRUM-211 (E3.1) | Dashboard tổng quan: thẻ số liệu, biểu đồ tuần, lọc chi nhánh và thời gian | D5-01 | `GET /api/v1/businesses/{id}/dashboard` |
| SCRUM-215 (E8.1) | Bảng giá, chọn gói, nâng cấp, gia hạn | D5-10 | `GET /api/v1/plans`, `GET /api/v1/businesses/{id}/subscription` |
| SCRUM-216 (E8.2) | Thanh toán VNPAY sandbox, thông tin xuất hoá đơn, tự kích hoạt gói | D5-11 | `POST /api/v1/businesses/{id}/checkouts`, `GET /api/v1/payments/vnpay/ipn`, `GET /api/v1/payments/vnpay/return` |
| SCRUM-257 (E6.1) | Cấu hình một quà tri ân cho mỗi cơ sở và cấp quà khi hoàn tất khảo sát, không phụ thuộc số sao | D3-12, M1-02, M1-06 | `GET/POST /api/v1/businesses/{id}/rewards`, `PUT /api/v1/businesses/{id}/rewards/{rewardId}` |
| SCRUM-258 (E6.2) | Hiển thị voucher đã cấp bằng mã và QR, kèm thời gian còn hiệu lực | M2-02 | Nhận voucher từ kết quả khảo sát đã hoàn tất |
| SCRUM-260 (E6.3) | Thu ngân quét/nhập voucher hợp lệ; ghi nhận quà đã gửi tại bàn bằng phương thức POS | M2-08 | `POST /api/v1/businesses/{id}/voucher-redemptions` |

Luồng đăng nhập và dữ liệu:

- **Email/mật khẩu**: backend tự xử lý (`backend/.../auth/`). Đọc tài khoản trong bảng `auth.users`
  bằng JDBC, so mật khẩu bằng bcrypt, rồi tự ký JWT (HS256, khoá `JWT_SECRET`). API:
  `POST /api/v1/public/auth/login`, `/register`, `/refresh`, `POST /api/v1/auth/logout`.
- **Google**: vẫn qua Supabase Auth; backend kiểm tra JWT của Supabase qua JWKS (ES256).
- Spring Security nhận cả hai loại JWT. Mọi repository đọc/ghi Supabase Postgres bằng câu SQL qua
  `JdbcTemplate` (lớp `backend/.../db/Db.java`); mỗi lời gọi đặt `role` và `request.jwt.claims` theo token
  nên RLS policy (`auth.uid()`) vẫn áp dụng. Việc không có người đăng nhập (cảnh báo, thanh toán, job)
  chạy với `role = service_role`.
- Ảnh tải lên (logo, đính kèm ticket) lưu trong bảng `stored_files` qua `POST /api/v1/files`
  (migration `database/n7_jdbc_stored_files.sql`). Flutter không truy cập CSDL trực tiếp.

Màu giao diện theo quy tắc 60-30-10 (`frontend/lib/core/theme/app_colors.dart`):
60% nền trung tính, 30% xanh slate cho menu bên / thông báo / khung thông tin,
10% cam cho nút hành động chính, mục menu đang chọn và liên kết.

Quy tắc giao diện các màn quản trị (`frontend/lib/core/widgets/admin_page.dart`), lấy các nguyên tắc
dùng được cho app từ [taste-skill](https://github.com/leonxlnx/taste-skill):

- Chữ tối thiểu 13px, phông Be Vietnam Pro. Chữ và nhãn nút đạt tương phản 4.5:1 ở cả giao diện sáng và tối.
- Khoảng cách theo thang `AppSpace`, lưới cột đều bằng `ResponsiveGrid`, kiểm tra ở bề rộng 1440px và 390px.
- Mỗi màn có một hành động chính dùng nút tô đặc. Nhãn nút gồm động từ và đối tượng, ví dụ "Lưu kênh".
- Chuyển động dưới 200ms, thẻ nhấc 2px khi rê chuột, tắt dịch chuyển khi người dùng bật giảm chuyển động.
- Không hiển thị số liệu, nhãn "phổ biến nhất" hay đánh giá không có dữ liệu thật.

## Môi trường

- Flutter 3.47.3, kèm Dart 3.13.3, hoặc phiên bản mới hơn tương thích.
- JDK 21. Đặt `JAVA_HOME` trỏ tới thư mục JDK nếu Maven Wrapper chưa nhận Java.
- Spring Boot 4.0.0. Maven Wrapper đã có sẵn, không cần cài Maven riêng.
- Chrome để chạy Web. Android cần Android SDK và thiết bị hoặc emulator.
  Build iOS cần macOS và Xcode.

## Cấu hình

Backend: sao chép `backend/.env.example` thành `backend/.env` và điền
`SUPABASE_PUBLISHABLE_KEY` (Supabase Dashboard > Project Settings > API Keys).
`GOOGLE_PLACES_API_KEY` là tuỳ chọn: khi có, nút "Kiểm tra kết nối" ở D3-05 lấy được tên
và địa chỉ địa điểm từ Google và trạng thái chuyển thành "Đã kết nối"; khi không có,
Place ID chỉ được kiểm tra định dạng và lưu với trạng thái "Chưa xác minh".

`DB_URL`, `DB_USERNAME`, `DB_PASSWORD` là kết nối JDBC tới Supabase Postgres (Dashboard > Connect >
Transaction pooler, cổng 6543, cần `prepareThreshold=0`). Host trực tiếp `db.<ref>.supabase.co` chỉ có
IPv6 nên dùng pooler. Thiếu `DB_PASSWORD` thì các việc không có người đăng nhập (gửi cảnh báo khi khách
góp ý, xác nhận thanh toán, cập nhật số liệu Google) bị bỏ qua.
`SUPABASE_SERVICE_ROLE_KEY` chỉ còn dùng cho Supabase Auth Admin (xác minh/đổi mật khẩu), chỉ đặt ở backend.
`VNPAY_TMN_CODE` và `VNPAY_HASH_SECRET` lấy từ email sau khi đăng ký merchant test tại
`https://sandbox.vnpayment.vn/devreg/`. `MAIL_*` là tuỳ chọn cho kênh Email.

Để bật E6.1, chạy `database/n6_e6_1_reward_issuance.sql` trong Supabase SQL Editor.
Nếu migration báo có nhiều quà cho cùng một cơ sở, hãy xử lý các cấu hình trùng trước
chạy lại; migration sẽ không xóa dữ liệu. Phát hành quà chạy qua JDBC với vai trò `service_role`
ở backend và chỉ cấp quyền gọi hàm phát hành cho `service_role`.

Để bật E6.3, sau khi đã áp dụng E6.1, chạy `database/n6_e6_3_voucher_redemptions.sql`
trong Supabase SQL Editor. Migration dùng bảng `voucher_redemptions` hiện có và giữ nguyên
chữ ký RPC `redeem_voucher` bốn tham số; overload bổ sung ghi nhận `POS`, `MANUAL_CODE`
hoặc `QR_SCAN`. Việc cập nhật trạng thái voucher và ghi nhận đổi được thực hiện cùng giao dịch;
chỉ nhân sự có vai trò phù hợp mới được gọi.

Frontend: sao chép `frontend/config/app.example.json` thành `frontend/config/app.json`
và điền publishable key. Hai file `.env` / `app.json` không được commit.

Supabase Auth (Dashboard > Authentication):

- URL Configuration: thêm `http://localhost:3000` vào Site URL / Redirect URLs.
- Sign In / Providers: bật Google và nhập OAuth Client ID / Secret từ Google Cloud
  để nút "Tiếp tục với Google" hoạt động.

## Chạy backend

Mở terminal tại thư mục gốc dự án:

```powershell
cd backend
.\mvnw.cmd spring-boot:run
```

Server chạy tại `http://localhost:8080`, mọi API nằm dưới `/api/v1` và cần token đăng nhập.
Có thể đổi cổng bằng biến môi trường `PORT`.

Trên macOS/Linux, dùng `sh ./mvnw spring-boot:run`.

## Chạy Flutter

Mở terminal khác tại thư mục gốc dự án:

```powershell
cd frontend
flutter pub get
flutter run -d chrome --web-port 3000 --dart-define-from-file=config/app.json
```
# mở hẳn port 3000
```
flutter run -d web-server --web-port 3000 --web-hostname localhost --dart-define-from-file=config/app.json
```


Ứng dụng chạy tại `http://localhost:3000` (cổng 3000 phải khớp `CORS_ALLOWED_ORIGINS`
của backend và Redirect URL của Supabase).
Để chạy trên Android/iOS, dùng `flutter devices`, sau đó `flutter run -d <device-id>`.

## Kiểm tra và build

Backend, từ thư mục `backend`:

```powershell
.\mvnw.cmd verify
```

Frontend, từ thư mục `frontend`:

```powershell
flutter analyze
flutter test
flutter build web --dart-define-from-file=config/app.json
```

## Phù hợp với dự án

Flutter có thể phục vụ ứng dụng quản lý và giao diện khách hàng; Spring Boot xử lý
nghiệp vụ và các tích hợp qua API. Với trang khảo sát mở qua QR và mục tiêu tải
dưới 1 giây trong tài liệu Epic/User Story, cần đo thời gian tải lần đầu của
Flutter Web trên thiết bị và mạng thực tế khi phát triển giao diện.
