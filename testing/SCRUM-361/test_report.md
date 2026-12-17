# Test Report — SCRUM-361: [E9.1] Kiểm thử tự động thu SĐT và gửi tin cảm ơn qua Zalo / SMS

## 1. Mục tiêu và phạm vi

Tự động hoá luồng chính của màn M2-01 (story SCRUM-146), chạy smoke test trong CI và hồi quy trên máy kiểm thử. Script: `e2e/scrum_275_e9_1_thank_you.spec.js`.

## 2. Môi trường

| Thành phần | Cấu hình |
| :-- | :-- |
| Mã nguồn | `dev` @ `e4e0112` (nhánh test `test/SCRUM-350-539-kiem-thu-duc-sprint2`) |
| Backend | Java 21, Spring Boot (JDBC), cổng 8080, `backend/.env` nhóm (Supabase thật); PLATFORM_ADMIN cấp tạm cho tài khoản thử qua `CXSHIELD_PLATFORM_ADMIN_EMAILS` (chỉ máy kiểm thử) |
| Frontend | Flutter Web, cổng 3000 |
| CSDL | Supabase nhóm `rpfuwnwanlbovozkykee` |
| Dữ liệu thử | Cơ sở thử "QA Kiem Thu 1612" (CN01, CN02), 3 tài khoản thử `qa.cx.*.1612@example.test` (Chủ cơ sở / Quản lý chi nhánh CN01 / Thu ngân CN02) đăng ký qua `POST /api/v1/public/auth/register` của backend local; SĐT thử 09000xxxxx. Không dùng tài khoản / cơ sở thật. Dữ liệu thử đã xoá sau kiểm thử |
| Công cụ | JUnit 5 (`./mvnw test`), `flutter test`, `curl` (thay Postman), Playwright, Supabase SQL (đối chiếu), trình duyệt Chromium 1440×900 |

## 3. Tổng hợp

| Tổng ca | Đạt | Lỗi đã biết (`test.fail`) | Bỏ qua khi không có token (CI) | Lỗi ngoài dự kiến |
| :-: | :-: | :-: | :-: | :-: |
| 8 | 6 | 2 | 4 | 0 |

- Có token: chạy 2 lần liên tiếp, cả hai lần **8/8 đạt** (gồm 2 ca lỗi đã biết được đánh dấu) → ổn định. Bằng chứng: `evidence/AUTO_playwright_co-token-lan1.txt`, `evidence/AUTO_playwright_co-token-lan2.txt`.
- Không token (giống CI): 4 đạt, 4 bỏ qua. Bằng chứng: `evidence/AUTO_playwright_khong-token.txt`.
- Đã thêm script vào bước Playwright của workflow `.github/workflows/smoke-test.yml`.

## 4. Bug liên quan

| Mã | Tiêu đề | Mức độ | Người sửa |
| :-- | :-- | :-- | :-- |
| SCRUM-619 | [E9.1] Không gửi tin thật qua Zalo/SMS (bộ gửi luôn mô phỏng) | High | Châu |
| SCRUM-620 | [E9.1] Khách tự đặt delayMinutes; không có màn cài thời gian gửi | Medium | Châu |

## 5. Kết luận

Kịch bản đã hoàn thành và chạy ổn định, nhưng story còn bug mở nên task chưa đóng theo mục 10.2 Test Plan. Khi dev sửa: chạy lại, bỏ `test.fail` của ca tương ứng.

## 6. Kiểm thử lại ngày 16/12/2026 (Châu báo đã sửa)

- **Mã nguồn:** `dev` @ `014f35d` (PR #93, commit `28736af` của Châu sửa SCRUM-618…624, 627, 628), nhánh test đã gộp `dev`.
- **Môi trường:** backend local cổng 8080 nối Supabase nhóm; web Flutter cổng 3000. Cơ sở thử mới "QA Kiem Thu Chau 1612" (Chi nhánh A, Chi nhánh B) với các tài khoản thử `qa.cx.*.c1612@example.test` (chủ cơ sở / quản lý chi nhánh A / thu ngân chi nhánh A / người ngoài cơ sở). SĐT thử 09000161xx. Dữ liệu thử đã xoá sau kiểm thử.
- **Unit test:** backend **955/955**, Flutter **467/467** đều đạt.
- **Playwright** (`e2e/scrum_273…`, `scrum_274…`, `scrum_275…`, `scrum_278…`, `scrum_212…`): có token 40/40 đạt (lần chạy cả bộ, TC-07 E21.1 bị quá thời gian chờ 30 s vì 10 lượt khảo sát tới CSDL ở xa, tăng lên 120 s và chạy lại thì đạt). Không token (giống CI): 14 đạt, 26 bỏ qua. Đã bỏ các `test.fail` của bug đã sửa.
- **Ca BLOCKED (theo Test Plan 2.2 mục 5.3):** "tin cảm ơn đến điện thoại thật" — nhóm chưa có khoá nhà cung cấp SMS / Zalo ZNS (thiếu `SMS_API_KEY`, `SMS_API_URL`, `ZALO_ZNS_TOKEN`, `ZALO_ZNS_TEMPLATE_ID`); chạy lại khi có khoá. Không chặn kết luận vì bug SCRUM-619 (hệ thống không gọi nhà cung cấp) đã được kiểm bằng máy chủ giả. Mã nguồn đã gọi HTTP API theo cấu hình `SMS_API_URL`, `SMS_API_KEY`, `ZALO_ZNS_TOKEN`, `ZALO_ZNS_TEMPLATE_ID`; khi triển khai cần điền các biến này. Kịch bản TC-06 chỉ chạy khi đặt `MESSAGING_PROVIDER=1`.

| Bug | Kết quả kiểm lại | Bằng chứng |
| :-- | :-- | :-- |
| SCRUM-619 Gửi tin thật qua Zalo ZNS / SMS | **PASS** (với máy chủ giả nhà cung cấp ở localhost:9099). SMS: gửi `Authorization: Bearer`, nhận 200 → SENT, lưu `provider_msg_id`. Zalo ZNS: gửi header `access_token`, SĐT chuẩn hoá 84…, template_id, template_data có nội dung + mã voucher → SENT. Tin hẹn giờ 1 phút được bộ hẹn giờ gửi qua ZNS khi tới hạn (không còn kẹt PENDING). Nhánh lỗi nhà cung cấp / thiếu khoá → FAILED: kiểm tra bằng unit test `DemoThankYouSenderTest`, `ThankYouMessageSchedulerTest` | ../SCRUM-360/evidence/retest-16-12-chau/flow_1.txt, ../SCRUM-360/evidence/retest-16-12-chau/619_mock_provider_requests.jsonl, ../SCRUM-360/evidence/retest-16-12-chau/mock_provider.py.txt |
| SCRUM-620 Khách không tự đặt thời gian gửi; màn cài đặt | **PASS**. Khách gửi `delayMinutes = 525600` bị bỏ qua (dùng cấu hình 0 phút → gửi ngay); cấu hình 1 phút thì tin hẹn đúng 1 phút dù khách gửi 0. Chủ đặt 2000 phút → 400; thu ngân đổi → 403. Màn Khuyến mãi & quà có card "Thời gian gửi tin cảm ơn (Zalo / SMS)", nút nhanh 0/15/60 phút, lưu thành công | ../SCRUM-360/evidence/retest-16-12-chau/flow_1.txt, ../SCRUM-360/evidence/retest-16-12-chau/620_cai-thoi-gian-gui.jpg |

**Kết luận lần 2:** các bug của E9.1 đều đạt, không còn bug mở thuộc story → **đạt** điều kiện kết thúc (mục 10.2), chuyển Done.
