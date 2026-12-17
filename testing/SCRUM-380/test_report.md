# Test Report — SCRUM-380: [E23.1] Kiểm thử mã nguồn quản lý API key

## 1. Mục tiêu và phạm vi

Kiểm tra logic, unit test, phân quyền, kiểm tra dữ liệu đầu vào, mã lỗi và bảo mật khoá của chức năng Quản lý API key (story SCRUM-176, task code SCRUM-282, commit `891d5ad`, đã merge vào `dev` qua PR #13).

Phạm vi: `backend/.../apikey/*`, `SecurityConfig` (mở `/api/v1/external/**`), `database/n5_e23_1_api_keys.sql`, `frontend/lib/features/d5_13_api_keys/*` (phần gọi API).

## 2. Môi trường

| Thành phần | Cấu hình |
| :-- | :-- |
| Mã nguồn | `dev` @ `70bcfeb` |
| Backend | Java 21.0.12, Spring Boot, cổng 8080, Supabase nhóm |
| Frontend | Flutter 3.47.3 Web, cổng 3000 |
| Trình duyệt | Chromium (browser pane Claude desktop), Windows 11 |
| Công cụ | JUnit 5 (`./mvnw test`), `flutter test`, `curl` |

## 3. Tổng hợp

| Tổng | PASS | FAIL | BLOCKED | NOT RUN | Bug |
| :-: | :-: | :-: | :-: | :-: | :-: |
| 13 | 6 | 6 | 1 | 0 | 5 |

Unit test: backend 605/605 đạt (sau khi tạm tách `SurveyRewardIssuerTest` bị lỗi biên dịch), trong đó `ApiKeyServiceTest` 6/6; Flutter `d5_13_api_keys_test.dart` 2/2.

## 4. Kết quả theo nhóm

| Nhóm | Kết quả |
| :-- | :-- |
| Unit test | Bộ test dev không biên dịch được (SCRUM-560); test của story đạt nhưng thiếu nhiều nhánh (SCRUM-558) |
| Phân quyền | Chặn đúng khi chưa đăng nhập và khi truy cập cơ sở / chi nhánh khác. Chưa kiểm tra được theo vai trò (thiếu tài khoản nhân viên), code chỉ kiểm tra quyền thấy chi nhánh |
| Kiểm tra đầu vào | Tên key rỗng / quá 100 ký tự, tham số sai định dạng đều trả 400 |
| Mã lỗi | Key không tồn tại trả 502 thay vì 401 (SCRUM-553); sai phương thức trả 500 thay vì 405 (SCRUM-559) |
| Bảo mật khoá | Đạt: chỉ lưu hash SHA-256, plain key hiện một lần, log không chứa key |
| Dữ liệu | Schema Supabase lệch code ở `api_keys`, `api_request_logs`, `customer_segments` → luồng chính không chạy (SCRUM-553) |
| Frontend | Gọi sai đường dẫn `/api/v1/api/v1` (SCRUM-554) |

## 5. Danh sách bug

| Mã | Tiêu đề | Mức độ | Trạng thái |
| :-- | :-- | :-- | :-- |
| SCRUM-553 | Bảng api_keys, api_request_logs, customer_segments trên Supabase lệch schema với code | Highest | To Do |
| SCRUM-554 | Màn API Key gọi sai đường dẫn /api/v1/api/v1 | High | To Do |
| SCRUM-558 | Unit test chưa phủ hết nhánh xử lý của API key và webhook | Low | To Do |
| SCRUM-559 | Sai phương thức / đường dẫn trả 500 thay vì 405 / 404 | Low | To Do |
| SCRUM-560 | SurveyRewardIssuerTest không biên dịch, mvnw test / spring-boot:run trên dev thất bại | Highest | To Do |

## 6. Kết luận

**Chưa đạt** điều kiện kết thúc (mục 10.2): còn 2 bug Highest (SCRUM-553, SCRUM-560) và 1 bug High (SCRUM-554) đang mở; TC-05 bị chặn vì thiếu tài khoản nhân viên thử nghiệm. Task chuyển sang **Blocked**, kiểm thử lại TC-01, TC-08, TC-09, TC-13 sau khi dev sửa.

## Kiểm thử lại trên dev ngày 11/12/2026 (sau khi Châu báo đã code xong)

- **Mã nguồn:** `dev` @ `b682641`. Từ 08/12 Châu chỉ có 1 commit trên dev (`f3cf545`, sửa đường dẫn màn phân khúc khách hàng E9.2), không có commit nào cho E23.1. Lỗi đường dẫn `/api/v1/api/v1` của màn API Key được Cường sửa trong `85c028d`.
- Backend chạy thật nối Supabase nhóm (JDBC). Unit test backend 836/836, Flutter 414/414.

| Test case | Bug | Kết quả | Ghi chú | Bằng chứng |
| :-- | :-- | :-- | :-- | :-- |
| — | SCRUM-553 | **FAIL** | Bảng `api_keys` thiếu `created_by`; `api_request_logs` thiếu `branch_id`, `http_method`, `http_status`, `ip_address`, `is_success`, `error_message` → mọi API key trả 502 | evidence/retest-dev-11-12/api-va-log.txt |
| — | SCRUM-554 | **PASS** | Đường dẫn đã đúng `/businesses/{id}/branches/{id}/api-keys` (Cường sửa `85c028d`) | ../SCRUM-381/evidence/retest-dev-11-12/ |
| — | SCRUM-555 | **FAIL** | `ApiKeysPage` vẫn tự bọc `AdminShell` trong khi route đã nằm trong shell → 2 lớp menu | ../SCRUM-381/evidence/retest-dev-11-12/FAIL_a_hai-lop-menu-va-502.jpg |
| — | SCRUM-558 | **FAIL** | ApiKeyServiceTest vẫn 6 test, không thêm nhánh nào | evidence/retest-dev-11-12/unit-tests.txt |
| — | SCRUM-559 | **FAIL (một phần)** | Đường dẫn không tồn tại đã trả 404; thiếu tham số / sai phương thức vẫn 500 kèm thông báo kỹ thuật | evidence/retest-dev-11-12/api-va-log.txt |

**Kết luận:** **Chưa đạt.** Còn SCRUM-553 (Highest), 555, 558, 559. Task giữ trạng thái Blocked.

## Kiểm thử lại trên dev ngày 13/12/2026 (lần 2, sau khi Châu báo đã sửa)

- **Mã nguồn:** `dev` @ `fac0407`. Châu đã đưa lên dev commit `05ec673` (sửa SCRUM-553, 555, 556, 557, 558, 559) và code webhook SCRUM-283 (`b7437b3`).
- Migration `n5_e23_1_api_keys.sql`, `n5_e23_2_webhooks.sql` chưa ai chạy trên Supabase; tester chạy theo đồng ý của Phạm Hữu Đức. `n4_e9_2_customer_segments.sql` vẫn chưa chạy.
- Backend thật (JDBC, `.env` mới), web cổng 3000. Unit test backend 912/912, Flutter 442/442.

| Mục | Bug | Kết quả | Ghi chú | Bằng chứng |
| :-- | :-- | :-- | :-- | :-- |
| Schema api_keys / api_request_logs | SCRUM-553 | **PASS (một phần)** | Sau migration: danh sách, nhật ký, tạo key đều chạy. Còn customer_segments thiếu branch_id → /external/customers 502 | evidence/retest-13-12/migration-va-log.txt |
| AdminShell lồng | SCRUM-555 | **PASS** | ApiKeysPage không còn tự bọc AdminShell | ../SCRUM-381/evidence/retest-13-12/PASS_a_mot-lop-menu.jpg |
| Khoá mã hoá webhook | SCRUM-557 | **PASS** | `cxshield.webhook.encryption-key=${CXSHIELD_WEBHOOK_ENCRYPTION_KEY:}`; .env.example có biến (file .env mới của nhóm chưa có) | — |
| Unit test | SCRUM-558 | **PASS** | ApiKeyServiceTest 6→11, Webhook* 32 test | evidence/retest-13-12/migration-va-log.txt |
| Lỗi 500 lộ kỹ thuật | SCRUM-559 | **PASS** | Thiếu tham số 400, sai phương thức 405, đường dẫn lạ 404, thông báo tiếng Việt | evidence/retest-13-12/api-559.txt |

**Kết luận:** SCRUM-555, 557, 558, 559 đạt → Done. SCRUM-553 còn phần customer_segments (migration n4_e9_2 chưa chạy) → giữ To Do. Task giữ Blocked.

## Kiểm thử lại trên dev ngày 15/12/2026 (lần 3, sau khi Châu báo đã sửa)

- Môi trường: dev @ dbed074 (gồm PR #64 sửa migration webhook), backend thật cổng 8080 + Supabase nhóm, web cổng 3000, tài khoản OWNER Krydecres Stores.
- CSDL: bảng `customer_segments` đã có `branch_id`…, hai cột cũ `webhooks.url`, `webhook_deliveries.event` đã hết NOT NULL (migration đã được chạy trước khi kiểm thử, tester không chạy thêm).
- Unit test: backend 894/894, Flutter 446/446 đạt.
- SCRUM-553: **ĐẠT** → Done. Tạo key trên giao diện, gọi `/external/customers` (mặc định, phân trang, lọc PROMOTERS/DETRACTORS) đều 200; tham số sai `size=abc` → 400 tiếng Việt; key sai/thu hồi → 401 INVALID_API_KEY. Bằng chứng: `evidence/retest-15-12/api-553.txt`.
- Ghi chú: bảng `customer_segments` đang 0 dòng nên danh sách khách rỗng; chưa kiểm được dữ liệu thật trả về.
- Kết luận: không còn bug mở cho E23.1 → **story đạt điều kiện kết thúc (10.2)**, chuyển Done.
