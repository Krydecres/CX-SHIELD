# Test Cases — SCRUM-380: [E23.1] Kiểm thử mã nguồn quản lý API key

- **Story:** SCRUM-176 [E23.1] Quản lý Mã Truy cập API (API Keys Management) — màn D5-13
- **Task code:** SCRUM-282 (Dang Ngoc Chau), commit `891d5ad`, đã merge vào `dev` qua PR #13
- **Loại kiểm thử:** Kiểm thử mã nguồn (qa-wb, hộp trắng)
- **Phiên bản kiểm thử:** `dev` @ `70bcfeb`
- **Người thực hiện:** Phạm Hữu Đức
- **Ngày thực hiện:** 08/12/2026

## 1. Điều kiện chuẩn bị

1. Backend chạy cổng `8080` từ nhánh `dev` với `backend/.env` của nhóm (Supabase thật). Do bug SCRUM-560, phải chạy `./mvnw spring-boot:run -Dmaven.test.skip=true`.
2. Web chạy cổng `3000` (backend chỉ cho phép CORS từ `http://localhost:3000`).
3. Tài khoản OWNER cơ sở Krydecres Stores (business `eb4daa18-…`, chi nhánh `97618787-…`).
4. Gọi API bằng `curl` (lưu nguyên request / response vào `evidence/api-*.txt`). Thay cho Postman collection: các lệnh `curl` trong file bằng chứng chạy lại được y hệt.

## 2. Danh sách test case

| ID | Nhóm | Tên test case | Điều kiện đầu vào | Các bước | Kết quả mong đợi | Kết quả thực tế | Trạng thái | Bằng chứng | Bug ID |
| :-- | :-- | :-- | :-- | :-- | :-- | :-- | :-- | :-- | :-- |
| TC-01 | Mã nguồn | Toàn bộ unit test backend chạy qua | `dev` @ `70bcfeb` | 1. `cd backend`<br>2. `./mvnw test` | Biên dịch xong, `Tests run: N, Failures: 0, Errors: 0` | BUILD FAILURE ở testCompile: `SurveyRewardIssuerTest` (SCRUM-257) `int cannot be converted to java.lang.Long`. Tạm tách file đó ra (không commit) thì 605/605 test đạt, gồm `ApiKeyServiceTest` 6/6. Flutter `d5_13_api_keys_test.dart` 2/2 đạt | **FAIL** | `evidence/TC-01_FAIL_mvn-test-dev.txt`, `evidence/mvn-test-all.txt`, `evidence/flutter-test-d5_13.txt` | SCRUM-560 |
| TC-02 | Mã nguồn | Mọi nhánh if/else, ngoại lệ có unit test | Đọc `ApiKeyService`, `ExternalIntegrationController`, `ApiKeyServiceTest` | 1. Đếm nhánh trong code<br>2. Đối chiếu tên test | Mỗi nhánh có ít nhất 1 test | Có test cho tạo key + hash, list không lộ key, authenticate ACTIVE/REVOKED/sai, revoke + regenerate, chặn chi nhánh khác, controller 403/200. Thiếu: revoke key đã REVOKED, 404 API_KEY_NOT_FOUND, regenerate key đã REVOKED, BUSINESS_NOT_FOUND, kẹp limit / page / size, hasMore, key rỗng, logRequest nuốt lỗi, controller 401 MISSING / INVALID | **FAIL** | `evidence/mvn-test-all.txt` | SCRUM-558 |
| TC-03 | Mã nguồn | Chưa đăng nhập hoặc JWT sai bị chặn | Backend dev | 1. `GET /api/v1/businesses/{b}/branches/{br}/api-keys` không có header<br>2. Gọi lại với `Authorization: Bearer abc.def.ghi` | Cả hai trả 401 | Cả hai trả 401 | **PASS** | `evidence/api-01_no-jwt.txt`, `evidence/api-02_bad-jwt.txt` | — |
| TC-04 | Mã nguồn | Chỉ truy cập được key của cơ sở / chi nhánh của mình | Đăng nhập OWNER | 1. Gọi API key với chi nhánh không thuộc cơ sở<br>2. Gọi với business id của cơ sở khác | Bị từ chối, không trả dữ liệu | 404 `BRANCH_NOT_FOUND` và 404 `BUSINESS_NOT_FOUND`, thông báo tiếng Việt. Thiết kế dùng 404 thay 403 để không lộ sự tồn tại của cơ sở, chấp nhận được | **PASS** | `evidence/api-09_owner-correct-path.txt` | — |
| TC-05 | Mã nguồn | Vai trò không phải OWNER / TECH_ADMIN không quản lý được API key | Cần tài khoản BRANCH_MANAGER hoặc nhân viên | 1. Đăng nhập vai trò nhân viên<br>2. Gọi `POST .../api-keys` | 403 | Không chạy được: nhóm chưa có tài khoản nhân viên thử nghiệm. **Rủi ro qua đọc code:** `requireAccess()` chỉ kiểm tra người gọi có thấy chi nhánh (RLS bảng `branches`), không kiểm tra vai trò, nên nhân viên thấy được chi nhánh có thể tạo key | **BLOCKED** | — | — |
| TC-06 | Mã nguồn | Backend kiểm tra dữ liệu đầu vào tên key | Đăng nhập OWNER | 1. `POST` với `{"name":"  "}`<br>2. `POST` với tên 101 ký tự | 400 kèm thông báo tiếng Việt | 400 `VALIDATION_ERROR`: "Tên API Key không được để trống." / "Tên API Key tối đa 100 ký tự." | **PASS** | `evidence/api-09_owner-correct-path.txt` | — |
| TC-07 | Mã nguồn | API ngoài thiếu key hoặc tham số sai định dạng | Backend dev | 1. `GET /api/v1/external/reviews` không header<br>2. Header `X-API-Key` toàn khoảng trắng<br>3. `?branchId=abc`<br>4. `?page=abc` | 1–2: 401 `MISSING_API_KEY`; 3–4: 400 | Đúng như mong đợi | **PASS** | `evidence/api-03_ext-no-key.txt`, `evidence/api-08_ext-blank-key.txt`, `evidence/api-05_ext-bad-branch-param.txt`, `evidence/api-06_ext-bad-page.txt` | — |
| TC-08 | Mã nguồn | API ngoài với key không tồn tại | Backend dev + Supabase nhóm | 1. `GET /api/v1/external/customers` với `X-API-Key: cxs_live_khongtontai` | 401 `INVALID_API_KEY` | 502 `UPSTREAM_ERROR`. Log: `column api_keys.created_by does not exist` | **FAIL** | `evidence/api-04_ext-invalid-key.txt`, `evidence/backend-dev.log` | SCRUM-553 |
| TC-09 | Mã nguồn | Luồng chính backend: liệt kê, tạo key, xem log | Đăng nhập OWNER, đường dẫn API đúng | 1. `GET .../api-keys`<br>2. `POST .../api-keys` tên hợp lệ<br>3. `GET .../api-keys/logs` | 200 / 201 / 200 | Cả 3 trả 502. Bảng `api_keys`, `api_request_logs`, `customer_segments` trên Supabase có schema cũ, thiếu cột code dùng | **FAIL** | `evidence/api-09_owner-correct-path.txt`, `evidence/supabase-schema-diff.txt` | SCRUM-553 |
| TC-10 | Mã nguồn | Mã lỗi HTTP đúng khi sai phương thức | Backend dev | 1. `POST /api/v1/external/reviews` | 405, body `{code, message}` tiếng Việt | 500, body khác định dạng: "Đã xảy ra lỗi máy chủ: Request method 'POST' is not supported" | **FAIL** | `evidence/api-07_ext-post.txt` | SCRUM-559 |
| TC-11 | Mã nguồn | Không lộ khoá bí mật | Diff commit `891d5ad`, log backend | 1. Tìm trong diff các chuỗi key / token<br>2. Đọc cách lưu key và ghi log | Không có secret trong code / log; key chỉ hiện 1 lần | Key lưu dạng SHA-256 (`key_hash`), chỉ `CreateApiKeyResponse` có `plainKey`; danh sách chỉ trả `keyPrefix` 16 ký tự; request log không ghi key; diff không chứa secret. Log backend không in key | **PASS** | `evidence/backend-dev.log` | — |
| TC-12 | Mã nguồn | Đặt tên, cấu trúc thư mục | Diff commit `891d5ad` | 1. Đối chiếu với module có sẵn (`account`, `alert`, `reward`) | Đúng quy ước | Package `apikey` + `dto`, migration `n5_e23_1_*.sql`, màn `d5_13_api_keys`, test `d5_13_api_keys_test.dart` theo đúng mẫu đang dùng. Chưa đối chiếu sheet Coding Conventions | **PASS** | — | — |
| TC-13 | Mã nguồn | Frontend gọi đúng đường dẫn API | `api_keys_api.dart`, `core/api/api_client.dart` | 1. Đọc đường dẫn truyền vào ApiClient<br>2. Đối chiếu tab Network khi mở D5-13 | `http://localhost:8080/api/v1/businesses/...` | `api_keys_api.dart` truyền `/api/v1/...` trong khi ApiClient đã thêm `/api/v1` → gọi `/api/v1/api/v1/...` → 500. Test Flutter dùng client giả nên không phát hiện | **FAIL** | `../SCRUM-381/evidence/TC-01_FAIL.jpg` | SCRUM-554 |

## 3. Tổng hợp

- **Tổng:** 13 — **PASS:** 6 — **FAIL:** 6 — **BLOCKED:** 1 — **NOT RUN:** 0
- **Bug:** SCRUM-553, SCRUM-554, SCRUM-558, SCRUM-559, SCRUM-560
