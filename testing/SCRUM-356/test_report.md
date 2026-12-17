# Test Report — SCRUM-356: [E24.1] Kiểm thử mã nguồn nhật ký thao tác hệ thống

## 1. Mục tiêu và phạm vi

Kiểm thử mã nguồn cho story SCRUM-178 [E24.1] Nhật ký Thao tác & Kiểm toán Hệ thống (task code SCRUM-274, màn D5-14), mã nguồn `dev` @ `e4e0112`. Test case: `testing/SCRUM-356/test_cases.md`.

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
| 7 | 5 | 2 | 0 | 0 | 2 |

## 4. Danh sách bug

| Mã | Tiêu đề | Mức độ | Người sửa |
| :-- | :-- | :-- | :-- |
| SCRUM-618 | [E24.1] Không ghi nhật ký sửa phản hồi, duyệt/đổi voucher | Medium | Châu |
| SCRUM-627 | [E24.1] Xuất Excel nhật ký luôn lỗi 400 INVALID_PAGE_SIZE | Medium | Châu |

## 5. Kết luận

**Chưa đạt** điều kiện kết thúc (mục 10.2): còn bug Medium / Low đang mở; task chờ dev sửa hoặc nhóm đồng ý dời sang sprint sau. Chạy lại các ca FAIL / BLOCKED sau khi dev sửa.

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
| Không đăng nhập sửa quy tắc / thêm từ khóa | **PASS**, 401 | evidence/retest-17-12-629/629_api_phan-quyen.txt (R-01), evidence/retest-17-12-629/629_playwright.txt (TC-01, TC-02) |
| Người ngoài cơ sở đọc / sửa quy tắc phân luồng, đọc / thêm / sửa từ khóa, áp mẫu ngành | **PASS**, cả 6 ca trả 403 (trước khi sửa: 200 và ghi đè cấu hình) | evidence/retest-17-12-629/629_api_phan-quyen.txt (R-02…R-06, R-13), evidence/retest-17-12-629/629_playwright.txt (TC-03, TC-04) |
| Thu ngân sửa quy tắc, thêm / xoá từ khóa | **PASS**, 403; thu ngân vẫn đọc được quy tắc (200) | evidence/retest-17-12-629/629_api_phan-quyen.txt (R-07…R-09, R-12), evidence/retest-17-12-629/629_playwright.txt (TC-05) |
| Chủ cơ sở và Quản lý chi nhánh vẫn sửa được (hồi quy) | **PASS**, 200 | evidence/retest-17-12-629/629_api_phan-quyen.txt (R-10, R-11, R-14…R-16) |

Kịch bản `e2e/scrum_212_e4_3_routing_rules_authz.spec.js` đã bỏ các dòng `test.fail`: 5/5 đạt khi có token, 2 đạt + 3 bỏ qua khi không có token (CI).

**Kết luận:** SCRUM-629 **đạt**, đóng bug.

## 8. Kiểm thử SCRUM-630 ngày 17/12/2026 (phát hiện khi xem CI dev, Cường đã sửa)

Bug: commit dbb1571 (SCRUM-270) gộp việc tải cấu hình voucher theo SĐT vào chung khối tải của trang D3-14. Cơ sở chưa có phần thưởng thì cả trang báo lỗi, mất phần giới hạn tần suất và chặn IP; CI frontend trên dev đỏ. Cường sửa ở 8225d67: tách riêng hai khối tải.

| Ca | Kết quả | Bằng chứng |
| :-- | :-- | :-- |
| Cơ sở chưa có phần thưởng mở D3-14: phần giới hạn tần suất và chặn IP vẫn hiện, lưu giới hạn tần suất thành công | **PASS** | evidence/retest-17-12-630/630-1_luu-rate-limit_co-so-chua-co-phan-thuong.jpg |
| Cùng cơ sở đó: mục "Giới hạn voucher theo SĐT" chỉ báo lỗi trong mục của nó | **PASS** (ghi chú: thông báo còn tiền tố kỹ thuật "Exception:") | evidence/retest-17-12-630/630-2_muc-voucher-SDT-bao-loi-rieng.jpg |
| Tạo phần thưởng (2 lần / 14 ngày), bấm Làm mới: mục voucher hiện đúng 2 và 14, có nút lưu | **PASS** | evidence/retest-17-12-630/630-3_co-phan-thuong_hien-2-lan-14-ngay.jpg |
| Widget test SCRUM-166 và D3-14 | **PASS** 9/9 | evidence/retest-17-12-630/630_flutter_fraud_tests.txt |
| Toàn bộ Flutter test | **PASS** 469/469 | evidence/retest-17-12-630/630_flutter_all.txt |
| CI trên dev @ 8225d67 | **PASS** cả 3 job (backend, frontend, smoke), lượt 50007874599 | — |

**Kết luận:** SCRUM-630 **đạt**, đóng bug.
