# Test Report — SCRUM-355: [E7.3] Kiểm thử tự động phân quyền vai trò và nhân sự (RBAC)

## 1. Mục tiêu và phạm vi

Tự động hoá luồng chính của màn D3-04 (story SCRUM-142), chạy smoke test trong CI và hồi quy trên máy kiểm thử. Script: `e2e/scrum_273_e7_3_staff.spec.js`.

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
| 9 | 9 | 0 | 6 | 0 |

- Có token: chạy 2 lần liên tiếp, cả hai lần **9/9 đạt** (gồm 0 ca lỗi đã biết được đánh dấu) → ổn định. Bằng chứng: `evidence/AUTO_playwright_co-token-lan1.txt`, `evidence/AUTO_playwright_co-token-lan2.txt`.
- Không token (giống CI): 3 đạt, 6 bỏ qua. Bằng chứng: `evidence/AUTO_playwright_khong-token.txt`.
- Đã thêm script vào bước Playwright của workflow `.github/workflows/smoke-test.yml`.

## 4. Bug liên quan

Không phát hiện bug qua kịch bản tự động.

## 5. Kết luận

**Đạt.** Kịch bản chạy ổn định, đã đưa vào CI.

## 6. Kiểm thử lại ngày 16/12/2026 (Châu báo đã sửa)

- **Mã nguồn:** `dev` @ `014f35d` (PR #93, commit `28736af` của Châu sửa SCRUM-618…624, 627, 628), nhánh test đã gộp `dev`.
- **Môi trường:** backend local cổng 8080 nối Supabase nhóm; web Flutter cổng 3000. Cơ sở thử mới "QA Kiem Thu Chau 1612" (Chi nhánh A, Chi nhánh B) với các tài khoản thử `qa.cx.*.c1612@example.test` (chủ cơ sở / quản lý chi nhánh A / thu ngân chi nhánh A / người ngoài cơ sở). SĐT thử 09000161xx. Dữ liệu thử đã xoá sau kiểm thử.
- **Unit test:** backend **955/955**, Flutter **467/467** đều đạt.
- **Playwright** (`e2e/scrum_273…`, `scrum_274…`, `scrum_275…`, `scrum_278…`, `scrum_212…`): có token 40/40 đạt (lần chạy cả bộ, TC-07 E21.1 bị quá thời gian chờ 30 s vì 10 lượt khảo sát tới CSDL ở xa, tăng lên 120 s và chạy lại thì đạt). Không token (giống CI): 14 đạt, 26 bỏ qua. Đã bỏ các `test.fail` của bug đã sửa.
- **Ca BLOCKED (theo Test Plan 2.2 mục 5.3):** "thư mời đến hộp thư thật" — máy kiểm thử không cấu hình SMTP (`MAIL_HOST` trống) nên `emailSent = false`; chạy lại khi có SMTP. Lời mời được lưu và tự kích hoạt quyền khi đăng ký đã kiểm tra đạt. Nhóm cần điền MAIL_* trên môi trường chạy thật (dùng chung cấu hình với cảnh báo E2.1).
- Kịch bản tự động bổ sung TC-10, TC-11, TC-12 cho lời mời.

| Bug | Kết quả kiểm lại | Bằng chứng |
| :-- | :-- | :-- |
| SCRUM-624 Mời nhân sự qua email; phụ đề D3-04 | **PASS**. `POST /staff/invitations` với email chưa đăng ký tạo lời mời PENDING; mời lại (khác hoa/thường) không nhân bản; người được mời đăng ký xong được tự gán CS_STAFF ở Chi nhánh B, lời mời biến khỏi danh sách; huỷ lời mời trả 204; quản lý chi nhánh mời bị 403; mời email đã là nhân sự trả 409. D3-04: phụ đề "toàn cơ sở …", có bộ lọc Chi nhánh, nhập email chưa đăng ký tự chuyển thành lời mời, có mục "Lời mời đang chờ đăng ký" và nút huỷ | ../SCRUM-354/evidence/retest-16-12-chau/624_api_1.txt, ../SCRUM-354/evidence/retest-16-12-chau/624_api_2.txt, ../SCRUM-354/evidence/retest-16-12-chau/624_d3-04_phu-de.jpg, ../SCRUM-354/evidence/retest-16-12-chau/624_d3-04_loi-moi.jpg |

**Kết luận lần 2:** các bug của E7.3 đều đạt, không còn bug mở thuộc story → **đạt** điều kiện kết thúc (mục 10.2), chuyển Done.
