# Test Report — SCRUM-539: [E36.2] Kiểm thử tự động chỉ số doanh thu SaaS

## 1. Mục tiêu và phạm vi

Tự động hoá luồng chính của màn D6-11 (story SCRUM-479), chạy smoke test trong CI và hồi quy trên máy kiểm thử. Script: `e2e/scrum_495_e36_2_saas_metrics.spec.js`.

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
| 10 | 10 | 0 | 7 | 0 |

- Có token: chạy 2 lần liên tiếp, cả hai lần **10/10 đạt** (gồm 0 ca lỗi đã biết được đánh dấu) → ổn định. Bằng chứng: `evidence/AUTO_playwright_co-token-lan1.txt`, `evidence/AUTO_playwright_co-token-lan2.txt`.
- Không token (giống CI): 3 đạt, 7 bỏ qua. Bằng chứng: `evidence/AUTO_playwright_khong-token.txt`.
- Đã thêm script vào bước Playwright của workflow `.github/workflows/smoke-test.yml`.

## 4. Bug liên quan

Không phát hiện bug qua kịch bản tự động.

## 5. Kết luận

**Đạt.** Kịch bản chạy ổn định, đã đưa vào CI.

## 6. Kiểm thử lại ngày 16/12/2026 (Hiếu báo đã sửa)

- **Mã nguồn:** `dev` @ `8cba9bc` — `5e69835` sửa SCRUM-626, `93021be` sửa SCRUM-625 (đã merge vào `dev`, nhánh test đã gộp `dev`).
- **Unit test:** backend 946/946 (SaasMetricsServiceTest 13, PlatformControllersSecurityTest 16), Flutter 463/463.
- **Ca thăm dò hộp trắng** (`evidence/QaProbeSaasMetricsTest.java.txt`, chạy tạm rồi gỡ): WB-06 thuê bao năm trả 10/2026 → MRR 10, 11, 12/2026 đều 100.000; WB-07 before_data = kênh cũ (ONLINE). Cả 2 ca **PASS**.
- **Giao diện D6-11** (tài khoản thử PLATFORM_ADMIN tạm, cơ sở thử "QA CN 1612b"): thẻ "Theo gói" hiện "Chưa có gói", thẻ "Theo kênh bán" hiện "Trực tiếp" / "Online"; gán Online → audit_logs `before {"channel":"DIRECT"}` → `after {"channel":"ONLINE"}`. **PASS**.
- **Playwright** `e2e/scrum_495_e36_2_saas_metrics.spec.js`: 9 đạt, 1 bỏ qua (TC-04 cần token tài khoản thường, đã đạt ở lần chạy trước).

| Bug | Kết quả kiểm lại | Bằng chứng |
| :-- | :-- | :-- |
| SCRUM-625 MRR thanh toán năm / quý; công thức churn | **PASS** — trải đều theo chu kỳ, chỉ tính tháng cơ sở còn hoạt động; tổng hợp dùng churned / activeStart giống từng dòng | ../SCRUM-537/evidence/retest-16-12/WB_probe_saas_metrics_PASS.txt |
| SCRUM-626 audit before_data; nhãn thẻ | **PASS** | ../SCRUM-538/evidence/retest-16-12/ |

**Kết luận lần 2:** không còn bug mở của E36.2 → **đạt** điều kiện kết thúc (mục 10.2), chuyển Done.
