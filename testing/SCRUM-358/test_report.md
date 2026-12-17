# Test Report — SCRUM-358: [E24.1] Kiểm thử tự động nhật ký thao tác hệ thống

## 1. Mục tiêu và phạm vi

Tự động hoá luồng chính của màn D5-14 (story SCRUM-178), chạy smoke test trong CI và hồi quy trên máy kiểm thử. Script: `e2e/scrum_274_e24_1_audit_logs.spec.js`.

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
| 7 | 6 | 1 | 5 | 0 |

- Sau khi áp dụng migration (16/12): chạy lại 7/7 đạt, chỉ còn TC-05 (SCRUM-627) là lỗi đã biết — `evidence/AUTO_playwright_sau-migration.txt`.
- Trước migration: chạy 2 lần liên tiếp, cả hai lần **7/7 đạt** (lúc đó gồm 2 ca lỗi đã biết: TC-03 SCRUM-617, TC-05 SCRUM-627) → ổn định. Bằng chứng: `evidence/AUTO_playwright_co-token-lan1.txt`, `evidence/AUTO_playwright_co-token-lan2.txt`.
- Không token (giống CI): 2 đạt, 5 bỏ qua. Bằng chứng: `evidence/AUTO_playwright_khong-token.txt`.
- Đã thêm script vào bước Playwright của workflow `.github/workflows/smoke-test.yml`.

## 4. Bug liên quan

| Mã | Tiêu đề | Mức độ | Người sửa |
| :-- | :-- | :-- | :-- |
| SCRUM-617 | [E24.1] Nhật ký luôn trống: migration n5_e24_1_audit_logs chưa áp dụng lên CSDL nhóm (đã sửa: migration áp dụng 16/12, Done) | High | Châu |
| SCRUM-627 | [E24.1] Xuất Excel nhật ký luôn lỗi 400 INVALID_PAGE_SIZE | Medium | Châu |

## 5. Kết luận

Kịch bản đã hoàn thành và chạy ổn định, nhưng story còn bug mở nên task chưa đóng theo mục 10.2 Test Plan. Khi dev sửa: chạy lại, bỏ `test.fail` của ca tương ứng.

## 6. Kiểm thử lại ngày 16/12/2026 (Châu báo đã sửa)

- **Mã nguồn:** `dev` @ `014f35d` (PR #93, commit `28736af` của Châu sửa SCRUM-618…624, 627, 628), nhánh test đã gộp `dev`.
- **Môi trường:** backend local cổng 8080 nối Supabase nhóm; web Flutter cổng 3000. Cơ sở thử mới "QA Kiem Thu Chau 1612" (Chi nhánh A, Chi nhánh B) với các tài khoản thử `qa.cx.*.c1612@example.test` (chủ cơ sở / quản lý chi nhánh A / thu ngân chi nhánh A / người ngoài cơ sở). SĐT thử 09000161xx. Dữ liệu thử đã xoá sau kiểm thử.
- **Unit test:** backend **955/955**, Flutter **467/467** đều đạt.
- **Playwright** (`e2e/scrum_273…`, `scrum_274…`, `scrum_275…`, `scrum_278…`, `scrum_212…`): có token 40/40 đạt (lần chạy cả bộ, TC-07 E21.1 bị quá thời gian chờ 30 s vì 10 lượt khảo sát tới CSDL ở xa, tăng lên 120 s và chạy lại thì đạt). Không token (giống CI): 14 đạt, 26 bỏ qua. Đã bỏ các `test.fail` của bug đã sửa.
- **Bug mới phát hiện khi kiểm thử lại (không thuộc E24.1):** **SCRUM-629** (High, gán Gun): API quy tắc phân luồng và từ khóa phễu E4.3 không kiểm tra quyền. Người không thuộc cơ sở đọc và sửa được cấu hình của cơ sở khác; thu ngân cũng sửa được. Nhật ký E24.1 vẫn ghi đúng các thao tác này. Bằng chứng: `routing_authz.txt`; kịch bản `e2e/scrum_212_e4_3_routing_rules_authz.spec.js`. Đã sửa và kiểm thử lại đạt ngày 17/12 (mục 7).

| Bug | Kết quả kiểm lại | Bằng chứng |
| :-- | :-- | :-- |
| SCRUM-618 Ghi nhật ký các thao tác story nêu | **PASS**. audit_logs có dòng (người, vai trò, trước/sau) cho: tạo/đổi trạng thái/xoá QR, đổi thời gian gửi tin cảm ơn, lưu kênh đánh giá, thu ngân xác nhận voucher (APPROVE VOUCHER_REDEMPTION), quản lý chi nhánh tạo/sửa/xoá mẫu trả lời, đổi quy tắc phân luồng, mời/huỷ lời mời nhân sự. Sửa khiếu nại và trả lời đánh giá: kiểm tra qua mã nguồn (`ComplaintService`, `ReviewInboxService` gọi `recordForUser`) vì cơ sở thử chưa có khiếu nại / đánh giá đồng bộ | ../SCRUM-356/evidence/retest-16-12-chau/flow_1.txt, ../SCRUM-356/evidence/retest-16-12-chau/flow_2.txt, ../SCRUM-356/evidence/retest-16-12-chau/618_d5-14_nhat-ky.jpg |
| SCRUM-627 Xuất Excel nhật ký | **PASS**. Chủ cơ sở xuất được tệp .xlsx 23 dòng (tiêu đề + 22 bản ghi, đủ cột thời gian / người / vai trò / hành động / đối tượng / trước / sau); quản lý chi nhánh xuất được; thu ngân 403. Nút "Xuất Excel" trên D5-14 trả 200 và báo đã xuất | ../SCRUM-356/evidence/retest-16-12-chau/flow_2.txt, ../SCRUM-356/evidence/retest-16-12-chau/audit_export.xlsx, ../SCRUM-356/evidence/retest-16-12-chau/627_xuat-excel.jpg |

**Kết luận lần 2:** các bug của E24.1 đều đạt, không còn bug mở thuộc story → **đạt** điều kiện kết thúc (mục 10.2), chuyển Done.

## 7. Kiểm thử lại SCRUM-629 ngày 17/12/2026

Châu sửa ở commit c3b1bd9 (PR #94): `FunnelSettingsController` kiểm tra người gọi có thuộc cơ sở hay không; thao tác sửa/xoá chỉ cho Chủ cơ sở và Quản lý chi nhánh. Kiểm thử trên nhánh dev @ dbb1571, backend chạy local, tài khoản thử `qa.cx.*.c1712@example.test` (đã xoá sau khi kiểm thử).

| Ca | Kết quả | Bằng chứng |
| :-- | :-- | :-- |
| Không đăng nhập sửa quy tắc / thêm từ khóa | **PASS**, 401 | ../SCRUM-356/evidence/retest-17-12-629/629_api_phan-quyen.txt (R-01), ../SCRUM-356/evidence/retest-17-12-629/629_playwright.txt (TC-01, TC-02) |
| Người ngoài cơ sở đọc / sửa quy tắc phân luồng, đọc / thêm / sửa từ khóa, áp mẫu ngành | **PASS**, cả 6 ca trả 403 (trước khi sửa: 200 và ghi đè cấu hình) | ../SCRUM-356/evidence/retest-17-12-629/629_api_phan-quyen.txt (R-02…R-06, R-13), ../SCRUM-356/evidence/retest-17-12-629/629_playwright.txt (TC-03, TC-04) |
| Thu ngân sửa quy tắc, thêm / xoá từ khóa | **PASS**, 403; thu ngân vẫn đọc được quy tắc (200) | ../SCRUM-356/evidence/retest-17-12-629/629_api_phan-quyen.txt (R-07…R-09, R-12), ../SCRUM-356/evidence/retest-17-12-629/629_playwright.txt (TC-05) |
| Chủ cơ sở và Quản lý chi nhánh vẫn sửa được (hồi quy) | **PASS**, 200 | ../SCRUM-356/evidence/retest-17-12-629/629_api_phan-quyen.txt (R-10, R-11, R-14…R-16) |

Kịch bản `e2e/scrum_212_e4_3_routing_rules_authz.spec.js` đã bỏ các dòng `test.fail`: 5/5 đạt khi có token, 2 đạt + 3 bỏ qua khi không có token (CI).

**Kết luận:** SCRUM-629 **đạt**, đóng bug.
