# Test Report — SCRUM-535: [E36.1] Kiểm thử chức năng quản trị cơ sở thuê bao

## 1. Mục tiêu và phạm vi

Kiểm thử chức năng (qa-bb, hộp đen, thủ công) cho story SCRUM-478 [E36.1] Quản trị Cơ sở Thuê bao, Hạn mức & Trạng thái Dùng thử (task code SCRUM-494, màn D6-10), mã nguồn `dev` @ `bbd8164`. Test case: `testing/SCRUM-535/test_cases.md`.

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
| 11 | 9 | 2 | 0 | 0 | 2 |

## 4. Danh sách bug

| Mã | Tiêu đề | Mức độ | Trạng thái |
| :-- | :-- | :-- | :-- |
| SCRUM-580 | Tạm khoá cơ sở không có tác dụng | High | To Do |
| SCRUM-588 | Thiếu unit test phân quyền / controller; thiếu audit ghi đè theo gói; lỗi nhỏ giao diện E36 | Low | To Do |

## 5. Kết luận

**Chưa đạt** điều kiện kết thúc (mục 10.2): còn bug mức High / Highest đang mở: SCRUM-580. Task chuyển sang **Blocked**, chạy lại các ca FAIL / BLOCKED sau khi dev sửa bug và nhóm có tài khoản thử.

## 6. Kiểm thử lại ngày 10/12/2026 (sau khi Hiếu báo đã sửa)

- **Mã nguồn kiểm thử lại:** nhánh `integration/all-security-fixes` @ `78bf733` (= `dev` @ `69b1d9a` + 9 nhánh `fix/SCRUM-580…588`). Chỉ bản sửa SCRUM-579 đã merge vào `dev`; các bản sửa còn lại **chưa merge vào `dev`** nên theo mục 9.5 Test Plan chưa chuyển bug sang Done.
- **Migration:** `n6_e32_1_2fa_hardening.sql`, `n6_e36_3_platform_audit.sql`, `n6_e36_3_support_access_read.sql` đã chạy trên Supabase nhóm (kiểm tra pg_policies / pg_proc).
- **Unit test:** backend 806/806, Flutter 401/401 (evidence/retest-10-12).

| Test case | Bug | Kết quả lần 2 | Ghi chú | Bằng chứng |
| :-- | :-- | :-- | :-- | :-- |
| TC-06 | SCRUM-588 | **PASS** | Nhập 0 → lỗi; chọn "30 ngày" → lỗi tự xoá | evidence/retest-10-12/TC-06_PASS_a/b |
| TC-07 | — | **PASS** | Tạm khoá Krydecres Stores thành công | evidence/retest-10-12/TC-07_PASS.jpg |
| TC-08 | SCRUM-580 | **FAIL (một phần)** | Tổng quan 403, khảo sát QR 403 (đạt); nhưng Khiếu nại (`/branches/{branchId}/complaints`) và Google Place vẫn 200 khi cơ sở bị khoá. Đã mở lại cơ sở | evidence/retest-10-12/TC-08_FAIL_a…c |

**Kết luận lần 2:** vẫn **chưa đạt** điều kiện kết thúc (mục 10.2). Còn SCRUM-580 (High, sửa chưa đủ). Task giữ trạng thái Blocked.

## 7. Kiểm thử lại ngày 11/12/2026 (lần 3, sau khi Hiếu báo đã sửa SCRUM-580, 588, 597)

- **Mã nguồn kiểm thử lại:** nhánh `integration/all-security-fixes` @ `8b3426c` (thêm so với lần 2: `dcf795c` sửa SCRUM-597, `27764f9` bổ sung test SCRUM-588, `11fe4de` gộp migration E36.3). **Vẫn chưa nhánh `fix/SCRUM-580…597` nào được merge vào `dev`** (dev @ `85c028d`), nên theo mục 9.5 Test Plan chưa chuyển bug nào sang Done.
- **Unit test:** backend 825/825, Flutter 413/413 (máy kiểm thử, không lỗi).
- **Script Playwright:** 3 lần chạy trên backend smoke: 26 passed / 23 skipped mỗi lần.

| Test case | Bug | Kết quả lần 3 | Ghi chú | Bằng chứng |
| :-- | :-- | :-- | :-- | :-- |
| TC-08 | SCRUM-580 | **FAIL** | Krydecres Stores SUSPENDED: Tổng quan 403 (đúng) nhưng Khiếu nại `/branches/{branchId}/complaints` và Google Place vẫn 200, hiện khiếu nại kèm SĐT khách. Đã mở lại cơ sở | evidence/retest-11-12/TC-08_FAIL_a…d |

**Kết luận lần 3:** **Chưa đạt** điều kiện kết thúc (mục 10.2): còn SCRUM-580 mức High. Task giữ trạng thái Blocked.

## 8. Kiểm thử lại trên dev ngày 11/12/2026 (bản sửa đã merge vào dev)

- **Mã nguồn:** `dev` @ `b682641`. Toàn bộ bản sửa SCRUM-580…588, 597 đã merge vào `dev` (`96c03a0` gộp nhánh integration, `762b1f5` SCRUM-580 chặn theo chi nhánh, `c37d7d7` SCRUM-597 khoá nút). Theo mục 9.5 Test Plan các bug đạt được chuyển sang **Done**.
- **Unit test:** backend 836/836, Flutter 414/414. **Playwright:** 3 lần chạy ổn định (ca của Hiếu đều đạt).
- Backend đã chuyển sang JDBC; kiểm thử giao diện chạy trên backend thật nối Supabase nhóm.

| Test case | Bug | Kết quả | Ghi chú | Bằng chứng |
| :-- | :-- | :-- | :-- | :-- |
| TC-08 | SCRUM-580 | **PASS** | Krydecres Stores SUSPENDED: Khiếu nại, đánh giá theo chi nhánh, Google Place, Tổng quan, khảo sát QR đều 403. Đã mở lại | evidence/retest-dev-11-12/TC-08_PASS_a…c |

**Kết luận:** Mọi bug của Hiếu đã Done. Story chưa đóng hẳn theo mục 10.2 vì còn ca **BLOCKED** do thiếu môi trường (tài khoản thử riêng, SMS, domain Google Workspace) và SCRUM-559 (Low, của Châu).
