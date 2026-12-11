# Test Report — SCRUM-500: [E32.1] Kiểm thử tự động bật 2FA, đổi mật khẩu và khôi phục tài khoản

## 1. Mục tiêu và phạm vi

Kiểm thử tự động (qa-auto) cho story SCRUM-466 [E32.1] Xác thực Hai lớp (2FA), Đổi mật khẩu & Khôi phục Tài khoản (task code SCRUM-482, màn D6-01), mã nguồn `dev` @ `bbd8164`. Test case: `testing/SCRUM-500/test_cases.md`.

## 2. Môi trường

| Thành phần | Cấu hình |
| :-- | :-- |
| Mã nguồn | `dev` @ `bbd8164` (nhánh test `test/SCRUM-498-503-534-542-hieu`) |
| Backend | Java 21.0.12, Spring Boot, cổng 8080, `backend/.env` nhóm (Supabase thật); profile `smoke` cho script tự động |
| Frontend | Flutter 3.47.3 Web, cổng 3000 (backend chỉ cho CORS từ `http://localhost:3000`) |
| CSDL | Supabase nhóm `rpfuwnwanlbovozkykee`, migration `n6_e32_account_security.sql`, `n6_e36_3_flags_support_access.sql` đã chạy |
| Trình duyệt | Chromium (browser pane Claude desktop), Windows 11, khổ 1440×900 và 375×812 |
| Công cụ | JUnit 5 (`./mvnw test`), `flutter test`, `curl` (thay Postman), Playwright 1.64.1, Supabase SQL (đối chiếu dữ liệu) |

## 3. Tổng hợp

| Tổng | PASS | FAIL | BLOCKED | NOT RUN | Bug |
| :-: | :-: | :-: | :-: | :-: | :-: |
| 11 | 7 | 0 | 4 | 0 | 1 |

Chạy 3 lần liên tiếp trên backend profile smoke (cùng 4 script E32/E36 + smoke QR): mỗi lần **26 passed, 23 skipped**, kết quả giống nhau → ổn định. Script đã thêm vào bước test của `.github/workflows/smoke-test.yml` trong nhánh test này; link lượt chạy CI sẽ có khi mở pull request vào `dev`.

## 4. Danh sách bug

| Mã | Tiêu đề | Mức độ | Trạng thái |
| :-- | :-- | :-- | :-- |
| SCRUM-585 | API khôi phục mật khẩu lộ email đã đăng ký | Medium | To Do |

## 5. Kết luận

**Chưa đạt** điều kiện kết thúc (mục 10.2): 4 test case BLOCKED (thiếu tài khoản thử / dịch vụ ngoài). Task chuyển sang **Blocked**, chạy lại các ca FAIL / BLOCKED sau khi dev sửa bug và nhóm có tài khoản thử.

## 6. Kiểm thử lại ngày 10/12/2026 (sau khi Hiếu báo đã sửa)

- **Mã nguồn kiểm thử lại:** nhánh `integration/all-security-fixes` @ `78bf733` (= `dev` @ `69b1d9a` + 9 nhánh `fix/SCRUM-580…588`). Chỉ bản sửa SCRUM-579 đã merge vào `dev`; các bản sửa còn lại **chưa merge vào `dev`** nên theo mục 9.5 Test Plan chưa chuyển bug sang Done.
- **Migration:** `n6_e32_1_2fa_hardening.sql`, `n6_e36_3_platform_audit.sql`, `n6_e36_3_support_access_read.sql` đã chạy trên Supabase nhóm (kiểm tra pg_policies / pg_proc).
- **Unit test:** backend 806/806, Flutter 401/401 (evidence/retest-10-12).

| Test case | Bug | Kết quả lần 2 | Ghi chú | Bằng chứng |
| :-- | :-- | :-- | :-- | :-- |
| TC-06, TC-07 | SCRUM-587 | **Cập nhật script** | Chính sách mật khẩu mới (≥10 ký tự, chữ hoa, số) làm 2 ca trả VALIDATION_ERROR sớm hơn → đổi dữ liệu thử theo chính sách mới, sinh bằng code | evidence/retest-10-12/playwright-run-1..3.txt |
| TC-01…TC-07 | — | **PASS** | Chạy lại 3 lần trên backend smoke của nhánh integration: 26 passed / 23 skipped mỗi lần | evidence/retest-10-12/playwright-run-1..3.txt |
| TC-11 | SCRUM-585 | **Giữ `test.fail`** | Bug đã sửa trên nhánh integration nhưng chưa vào `dev`; bỏ `test.fail` khi bản sửa merge vào `dev` | — |

**Kết luận lần 2:** vẫn **chưa đạt** điều kiện kết thúc (mục 10.2). Script đã cập nhật theo chính sách mật khẩu mới; nhóm B vẫn BLOCKED (thiếu token tài khoản thử). Task giữ trạng thái Blocked.

## 7. Kiểm thử lại ngày 11/12/2026 (lần 3, sau khi Hiếu báo đã sửa SCRUM-580, 588, 597)

- **Mã nguồn kiểm thử lại:** nhánh `integration/all-security-fixes` @ `8b3426c` (thêm so với lần 2: `dcf795c` sửa SCRUM-597, `27764f9` bổ sung test SCRUM-588, `11fe4de` gộp migration E36.3). **Vẫn chưa nhánh `fix/SCRUM-580…597` nào được merge vào `dev`** (dev @ `85c028d`), nên theo mục 9.5 Test Plan chưa chuyển bug nào sang Done.
- **Unit test:** backend 825/825, Flutter 413/413 (máy kiểm thử, không lỗi).
- **Script Playwright:** 3 lần chạy trên backend smoke: 26 passed / 23 skipped mỗi lần.

| Test case | Bug | Kết quả lần 3 | Ghi chú | Bằng chứng |
| :-- | :-- | :-- | :-- | :-- |
| TC-01…TC-07 | — | **PASS** | 3 lần chạy ổn định; TC-11 vẫn `test.fail` vì bản sửa SCRUM-585 chưa vào `dev` | evidence/retest-11-12/playwright-run-1..3.txt |

**Kết luận lần 3:** Script ổn định; nhóm B vẫn BLOCKED. Task giữ trạng thái Blocked.

## 8. Kiểm thử lại trên dev ngày 11/12/2026 (bản sửa đã merge vào dev)

- **Mã nguồn:** `dev` @ `b682641`. Toàn bộ bản sửa SCRUM-580…588, 597 đã merge vào `dev` (`96c03a0` gộp nhánh integration, `762b1f5` SCRUM-580 chặn theo chi nhánh, `c37d7d7` SCRUM-597 khoá nút). Theo mục 9.5 Test Plan các bug đạt được chuyển sang **Done**.
- **Unit test:** backend 836/836, Flutter 414/414. **Playwright:** 3 lần chạy ổn định (ca của Hiếu đều đạt).
- Backend đã chuyển sang JDBC; kiểm thử giao diện chạy trên backend thật nối Supabase nhóm.

| Test case | Bug | Kết quả | Ghi chú | Bằng chứng |
| :-- | :-- | :-- | :-- | :-- |
| TC-01…TC-07 | — | **PASS** | 3 lần chạy ổn định trên dev | evidence/retest-dev-11-12/playwright-run-1..3.txt |
| TC-11 | SCRUM-585 | **Bỏ `test.fail`** | Bản sửa đã vào dev nên bỏ đánh dấu lỗi đã biết; ca thuộc nhóm B (cần KNOWN_EMAIL) | e2e/scrum_482_e32_1_2fa_recovery.spec.js |

**Kết luận:** Mọi bug của Hiếu đã Done. Story chưa đóng hẳn theo mục 10.2 vì còn ca **BLOCKED** do thiếu môi trường (tài khoản thử riêng, SMS, domain Google Workspace) và SCRUM-559 (Low, của Châu).
