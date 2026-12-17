# Test Report — SCRUM-501: [E32.2] Kiểm thử mã nguồn đăng nhập Google giới hạn domain

## 1. Mục tiêu và phạm vi

Kiểm thử mã nguồn (qa-wb, hộp trắng) cho story SCRUM-467 [E32.2] Đăng nhập Doanh nghiệp bằng Google OAuth giới hạn Domain (task code SCRUM-483, màn D6-02), mã nguồn `dev` @ `bbd8164`. Test case: `testing/SCRUM-501/test_cases.md`.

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
| 8 | 5 | 3 | 0 | 0 | 3 |

## 4. Danh sách bug

| Mã | Tiêu đề | Mức độ | Trạng thái |
| :-- | :-- | :-- | :-- |
| SCRUM-559 | Sai phương thức / thiếu tham số trả 500 thay vì 4xx (bug cũ của E23, cùng gốc) | Low | To Do (bug cũ, đã comment thêm) |
| SCRUM-581 | Bật bắt buộc Google khi email OWNER ngoài domain → OWNER tự khoá mình | High | To Do |
| SCRUM-588 | Thiếu unit test phân quyền / controller; thiếu audit ghi đè theo gói; lỗi nhỏ giao diện E36 | Low | To Do |

## 5. Kết luận

**Chưa đạt** điều kiện kết thúc (mục 10.2): còn bug mức High / Highest đang mở: SCRUM-581. Task chuyển sang **Blocked**, chạy lại các ca FAIL / BLOCKED sau khi dev sửa bug và nhóm có tài khoản thử.

## 6. Kiểm thử lại ngày 10/12/2026 (sau khi Hiếu báo đã sửa)

- **Mã nguồn kiểm thử lại:** nhánh `integration/all-security-fixes` @ `78bf733` (= `dev` @ `69b1d9a` + 9 nhánh `fix/SCRUM-580…588`). Chỉ bản sửa SCRUM-579 đã merge vào `dev`; các bản sửa còn lại **chưa merge vào `dev`** nên theo mục 9.5 Test Plan chưa chuyển bug sang Done.
- **Migration:** `n6_e32_1_2fa_hardening.sql`, `n6_e36_3_platform_audit.sql`, `n6_e36_3_support_access_read.sql` đã chạy trên Supabase nhóm (kiểm tra pg_policies / pg_proc).
- **Unit test:** backend 806/806, Flutter 401/401 (evidence/retest-10-12).

| Test case | Bug | Kết quả lần 2 | Ghi chú | Bằng chứng |
| :-- | :-- | :-- | :-- | :-- |
| TC-02 | SCRUM-588 | **FAIL (một phần)** | Có thêm test cho updateSsoEnforce (OWNER_EMAIL_NOT_ALLOWED) trong AccountSecurityServiceTest; vẫn thiếu test controller / widget D6-02 | evidence/retest-10-12/mvn-test-summary.txt |
| TC-06 | SCRUM-559 | **FAIL** | Thiếu tham số email vẫn trả 500 — bug của Châu, chưa sửa | evidence/retest-10-12/TC-06_FAIL_domain-policy.txt |
| TC-07 | SCRUM-581 | **PASS** | `updateSsoEnforce` kiểm tra domain email người bật; `/businesses/*/security/**` được miễn SSO nên luôn tắt lại được | — |

**Kết luận lần 2:** vẫn **chưa đạt** điều kiện kết thúc (mục 10.2). SCRUM-581 đạt (chờ merge); còn SCRUM-559 (Châu) và SCRUM-588 (một phần). Task giữ trạng thái Blocked.

## 7. Kiểm thử lại ngày 11/12/2026 (lần 3, sau khi Hiếu báo đã sửa SCRUM-580, 588, 597)

- **Mã nguồn kiểm thử lại:** nhánh `integration/all-security-fixes` @ `8b3426c` (thêm so với lần 2: `dcf795c` sửa SCRUM-597, `27764f9` bổ sung test SCRUM-588, `11fe4de` gộp migration E36.3). **Vẫn chưa nhánh `fix/SCRUM-580…597` nào được merge vào `dev`** (dev @ `85c028d`), nên theo mục 9.5 Test Plan chưa chuyển bug nào sang Done.
- **Unit test:** backend 825/825, Flutter 413/413 (máy kiểm thử, không lỗi).
- **Script Playwright:** 3 lần chạy trên backend smoke: 26 passed / 23 skipped mỗi lần.

| Test case | Bug | Kết quả lần 3 | Ghi chú | Bằng chứng |
| :-- | :-- | :-- | :-- | :-- |
| TC-02 | SCRUM-588 | **PASS** | Có test controller SSO (`ssoDomainsRequireAuthentication`) và test service `updateSsoEnforce` | ../SCRUM-498/evidence/retest-11-12/unit-tests.txt |
| TC-06 | SCRUM-559 | **FAIL** | Thiếu tham số email vẫn trả 500 — bug của Châu, chưa sửa | evidence/retest-10-12/TC-06_FAIL_domain-policy.txt |

**Kết luận lần 3:** SCRUM-581, 588 đạt (chờ merge); còn SCRUM-559 (Châu). Task giữ trạng thái Blocked.

## 8. Kiểm thử lại trên dev ngày 11/12/2026 (bản sửa đã merge vào dev)

- **Mã nguồn:** `dev` @ `b682641`. Toàn bộ bản sửa SCRUM-580…588, 597 đã merge vào `dev` (`96c03a0` gộp nhánh integration, `762b1f5` SCRUM-580 chặn theo chi nhánh, `c37d7d7` SCRUM-597 khoá nút). Theo mục 9.5 Test Plan các bug đạt được chuyển sang **Done**.
- **Unit test:** backend 836/836, Flutter 414/414. **Playwright:** 3 lần chạy ổn định (ca của Hiếu đều đạt).
- Backend đã chuyển sang JDBC; kiểm thử giao diện chạy trên backend thật nối Supabase nhóm.

| Test case | Bug | Kết quả | Ghi chú | Bằng chứng |
| :-- | :-- | :-- | :-- | :-- |
| TC-02, TC-07 | SCRUM-581, 588 | **PASS** | Bản sửa đã có trên dev | ../SCRUM-498/evidence/retest-dev-11-12/unit-tests.txt |
| TC-06 | SCRUM-559 | **FAIL** | `GET /public/auth/domain-policy` thiếu email vẫn trả 500 — bug của Châu | ../SCRUM-380/evidence/retest-dev-11-12/api-va-log.txt |

**Kết luận:** Mọi bug của Hiếu đã Done. Story chưa đóng hẳn theo mục 10.2 vì còn ca **BLOCKED** do thiếu môi trường (tài khoản thử riêng, SMS, domain Google Workspace) và SCRUM-559 (Low, của Châu).
