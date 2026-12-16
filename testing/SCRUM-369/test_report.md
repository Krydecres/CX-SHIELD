# Test Report — SCRUM-369: [E21.1] Kiểm thử chức năng kênh đánh giá theo ngành

## 1. Mục tiêu và phạm vi

Kiểm thử chức năng cho story SCRUM-172 [E21.1] Tùy biến Kênh Điều hướng Đánh giá theo Ngành hàng (task code SCRUM-278, màn D3-08), mã nguồn `dev` @ `e4e0112`. Test case: `testing/SCRUM-369/test_cases.md`.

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

| Tổng | PASS | FAIL | BLOCKED | NOT RUN | Bug |
| :-: | :-: | :-: | :-: | :-: | :-: |
| 8 | 5 | 3 | 0 | 0 | 3 |

## 4. Danh sách bug

| Mã | Tiêu đề | Mức độ | Người sửa |
| :-- | :-- | :-- | :-- |
| SCRUM-621 | [E21.1] D3-08 luôn cấu hình chi nhánh đầu tiên | Medium | Châu |
| SCRUM-622 | [E21.1] M1-02 luôn ghi "Google Maps" dù điều hướng sang kênh khác | Medium | Châu |
| SCRUM-623 | [E21.1] Lỗi kiểm tra dữ liệu thành 500; URL "https://" hợp lệ; đổi tên kênh GOOGLE; thiếu test | Medium | Châu |

## 5. Kết luận

**Chưa đạt** điều kiện kết thúc (mục 10.2): còn bug Medium / Low đang mở; task chờ dev sửa hoặc nhóm đồng ý dời sang sprint sau. Chạy lại các ca FAIL / BLOCKED sau khi dev sửa.

## 6. Kiểm thử lại ngày 16/12/2026 (Châu báo đã sửa)

- **Mã nguồn:** `dev` @ `014f35d` (PR #93, commit `28736af` của Châu sửa SCRUM-618…624, 627, 628), nhánh test đã gộp `dev`.
- **Môi trường:** backend local cổng 8080 nối Supabase nhóm; web Flutter cổng 3000. Cơ sở thử mới "QA Kiem Thu Chau 1612" (Chi nhánh A, Chi nhánh B) với các tài khoản thử `qa.cx.*.c1612@example.test` (chủ cơ sở / quản lý chi nhánh A / thu ngân chi nhánh A / người ngoài cơ sở). SĐT thử 09000161xx. Dữ liệu thử đã xoá sau kiểm thử.
- **Unit test:** backend **955/955**, Flutter **467/467** đều đạt.
- **Playwright** (`e2e/scrum_273…`, `scrum_274…`, `scrum_275…`, `scrum_278…`, `scrum_212…`): có token 40/40 đạt (lần chạy cả bộ, TC-07 E21.1 bị quá thời gian chờ 30 s vì 10 lượt khảo sát tới CSDL ở xa, tăng lên 120 s và chạy lại thì đạt). Không token (giống CI): 14 đạt, 26 bỏ qua. Đã bỏ các `test.fail` của bug đã sửa.
- **Ghi nhận ngoài phạm vi:** ở khổ 375 px, hàng 5 sao của màn M1-01 tràn phải 13 px (ngôi sao thứ 5 bị cắt, ảnh `m1-01_tran-ngang-375.jpg`). Màn này thuộc E1.x, không phải E21.1; đã báo lại cho nhóm, chưa tạo bug.

| Bug | Kết quả kiểm lại | Bằng chứng |
| :-- | :-- | :-- |
| SCRUM-621 D3-08 theo chi nhánh đang chọn | **PASS**. Đổi chi nhánh trên thanh trên cùng từ A sang B thì D3-08 tải lại đúng cấu hình của B, phụ đề ghi "Chi nhánh đang cấu hình: Chi nhanh B" | ../SCRUM-369/evidence/retest-16-12-chau/621_d3-08_chi-nhanh-A.jpg, ../SCRUM-369/evidence/retest-16-12-chau/621_d3-08_chi-nhanh-B.jpg |
| SCRUM-622 M1-02 ghi đúng tên kênh | **PASS**. 8 lượt chấm 5 sao: TripAdvisor 5, Fanpage 3; `platformName` khớp `reviewDirectUrl`. Màn M1-02 hiện "M1-02: Đánh giá Fanpage", nút "Đăng Đánh Giá Lên Fanpage" | ../SCRUM-369/evidence/retest-16-12-chau/flow_2.txt, ../SCRUM-369/evidence/retest-16-12-chau/622_m1-02_fanpage.jpg |
| SCRUM-623 Mã lỗi đúng; URL chặt; giữ tên GOOGLE | **PASS**. URL "https://" và "ftp://…" → 400; tổng 90% → 400; thu ngân lưu → 403; xem chi nhánh không thuộc / không tồn tại → 404 (trước đây đều 500). Lưu lại dòng GOOGLE với tên hiển thị "Google Maps" → CSDL vẫn `GOOGLE` | ../SCRUM-369/evidence/retest-16-12-chau/flow_2.txt |
| SCRUM-628 Tắt kênh vắng mặt trong yêu cầu | **PASS**. Lưu TripAdvisor 60% + Fanpage 40% (không gửi Google) → dòng GOOGLE chuyển `is_active = false`, tỷ lệ 0, DISCONNECTED; tổng tỷ lệ đang bật = 100% | ../SCRUM-369/evidence/retest-16-12-chau/flow_2.txt |

**Kết luận lần 2:** các bug của E21.1 đều đạt, không còn bug mở thuộc story → **đạt** điều kiện kết thúc (mục 10.2), chuyển Done.
