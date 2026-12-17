# Test Report — SCRUM-541: [E36.3] Kiểm thử chức năng truy cập hỗ trợ và cờ tính năng

## 1. Mục tiêu và phạm vi

Kiểm thử chức năng (qa-bb, hộp đen, thủ công) cho story SCRUM-480 [E36.3] Truy cập Hỗ trợ có Kiểm soát & Cờ Tính năng theo Gói (task code SCRUM-496, màn D6-12), mã nguồn `dev` @ `bbd8164`. Test case: `testing/SCRUM-541/test_cases.md`.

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
| 14 | 12 | 2 | 0 | 0 | 2 |

## 4. Danh sách bug

| Mã | Tiêu đề | Mức độ | Trạng thái |
| :-- | :-- | :-- | :-- |
| SCRUM-583 | Phiên hỗ trợ chỉ ghi nhật ký, không cấp quyền vào cơ sở | Medium | To Do |
| SCRUM-584 | Tắt cờ chỉ ẩn tab trên điện thoại, desktop / API vẫn dùng được | Medium | To Do |

## 5. Kết luận

**Chưa đạt** điều kiện kết thúc (mục 10.2): còn bug đang mở: SCRUM-583, SCRUM-584. Task chuyển sang **Blocked**, chạy lại các ca FAIL / BLOCKED sau khi dev sửa bug và nhóm có tài khoản thử.

## 6. Kiểm thử lại ngày 10/12/2026 (sau khi Hiếu báo đã sửa)

- **Mã nguồn kiểm thử lại:** nhánh `integration/all-security-fixes` @ `78bf733` (= `dev` @ `69b1d9a` + 9 nhánh `fix/SCRUM-580…588`). Chỉ bản sửa SCRUM-579 đã merge vào `dev`; các bản sửa còn lại **chưa merge vào `dev`** nên theo mục 9.5 Test Plan chưa chuyển bug sang Done.
- **Migration:** `n6_e32_1_2fa_hardening.sql`, `n6_e36_3_platform_audit.sql`, `n6_e36_3_support_access_read.sql` đã chạy trên Supabase nhóm (kiểm tra pg_policies / pg_proc).
- **Unit test:** backend 806/806, Flutter 401/401 (evidence/retest-10-12).

| Test case | Bug | Kết quả lần 2 | Ghi chú | Bằng chứng |
| :-- | :-- | :-- | :-- | :-- |
| TC-07 | SCRUM-584 | **PASS** | Desktop: sidebar ẩn "Đánh giá Google", mở /#/reviews bị chuyển về Tổng quan | evidence/retest-10-12/TC-07_PASS_a…c |
| TC-09 | SCRUM-588 | **PASS** | Ghi đè theo gói có dòng audit_logs (thêm và gỡ) | evidence/retest-10-12/TC-09_PASS_a/b |
| TC-13 | SCRUM-583 | **PASS** | "Vào cơ sở" → xem Tổng quan QA Test Branch 01 với vai trò SUPPORT, có banner + nút Thoát; audit CREATE/LOGIN/REVOKE | evidence/retest-10-12/TC-13_PASS_a…c |
| TC-15 (mới) | SCRUM-597 | **FAIL** | Thoát phiên hỗ trợ không trả lại chi nhánh đang chọn; màn Khiếu nại của Krydecres Stores gọi API chi nhánh của QA Test Branch 01 | evidence/retest-10-12/TC-15_FAIL_a…c |

**Kết luận lần 2:** vẫn **chưa đạt** điều kiện kết thúc (mục 10.2). SCRUM-583, 584 đạt (chờ merge); phát sinh bug mới SCRUM-597. Task giữ trạng thái Blocked.

## 7. Kiểm thử lại ngày 11/12/2026 (lần 3, sau khi Hiếu báo đã sửa SCRUM-580, 588, 597)

- **Mã nguồn kiểm thử lại:** nhánh `integration/all-security-fixes` @ `8b3426c` (thêm so với lần 2: `dcf795c` sửa SCRUM-597, `27764f9` bổ sung test SCRUM-588, `11fe4de` gộp migration E36.3). **Vẫn chưa nhánh `fix/SCRUM-580…597` nào được merge vào `dev`** (dev @ `85c028d`), nên theo mục 9.5 Test Plan chưa chuyển bug nào sang Done.
- **Unit test:** backend 825/825, Flutter 413/413 (máy kiểm thử, không lỗi).
- **Script Playwright:** 3 lần chạy trên backend smoke: 26 passed / 23 skipped mỗi lần.

| Test case | Bug | Kết quả lần 3 | Ghi chú | Bằng chứng |
| :-- | :-- | :-- | :-- | :-- |
| TC-15 | SCRUM-597 | **PASS** | Vào phiên hỗ trợ QA Test Branch 01 → Thoát: sidebar và ô chi nhánh về Krydecres Stores sau 3 giây, mọi API sau khi thoát dùng chi nhánh của mình, màn Khiếu nại đúng dữ liệu. Phiên đã kết thúc | evidence/retest-11-12/TC-15_PASS_a…f |

**Kết luận lần 3:** SCRUM-597 đạt (chờ merge vào `dev`). Story E36.3 vẫn chưa đạt điều kiện kết thúc vì bản sửa chưa vào `dev`. Task giữ trạng thái Blocked.

## 8. Kiểm thử lại trên dev ngày 11/12/2026 (bản sửa đã merge vào dev)

- **Mã nguồn:** `dev` @ `b682641`. Toàn bộ bản sửa SCRUM-580…588, 597 đã merge vào `dev` (`96c03a0` gộp nhánh integration, `762b1f5` SCRUM-580 chặn theo chi nhánh, `c37d7d7` SCRUM-597 khoá nút). Theo mục 9.5 Test Plan các bug đạt được chuyển sang **Done**.
- **Unit test:** backend 836/836, Flutter 414/414. **Playwright:** 3 lần chạy ổn định (ca của Hiếu đều đạt).
- Backend đã chuyển sang JDBC; kiểm thử giao diện chạy trên backend thật nối Supabase nhóm.

| Test case | Bug | Kết quả | Ghi chú | Bằng chứng |
| :-- | :-- | :-- | :-- | :-- |
| TC-15 | SCRUM-597 | **PASS** | Nút "Vào cơ sở" bị khoá khi đang tải (bấm 2 lần chỉ 1 request); thoát trả đúng chi nhánh cơ sở mình. Phiên đã kết thúc | evidence/retest-dev-11-12/TC-15_PASS_a…d |

**Kết luận:** Mọi bug của Hiếu đã Done. Story chưa đóng hẳn theo mục 10.2 vì còn ca **BLOCKED** do thiếu môi trường (tài khoản thử riêng, SMS, domain Google Workspace) và SCRUM-559 (Low, của Châu).
