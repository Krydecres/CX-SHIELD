# Báo cáo Kết quả Kiểm thử Mã nguồn — SCRUM-259

- **Mã công việc (Jira):** `SCRUM-259`
- **Tiêu đề:** `[E6.2] Kiểm thử mã nguồn màn nhận và lưu voucher`
- **Story cha:** `SCRUM-138` (`[E6.2] Màn hình Nhận & Lưu voucher`)
- **Task code đối ứng:** `SCRUM-258` (`7230ef5`, kèm luồng cấp voucher `SCRUM-257` `202f789` & bản vá `064d9a8`)
- **Người thực hiện:** Dong Gun Lê Ngô (Tester / QA White-box)
- **Repository:** `Krydecres/CX-SHIELD`
- **Nhánh gốc được kiểm thử:** `origin/dev` (commit `41c0795`)
- **Nhánh kiểm thử:** `test/SCRUM-259-e6-2-voucher`
- **Tài liệu kế hoạch kiểm thử:** [test-plan.md](test-plan.md)
- **Ngày thực hiện:** `07/12/2026`
- **Kết luận tổng thể:** **CHƯA ĐẠT (Cần Dev khắc phục 6 bug đã xác nhận, đặc biệt lỗi biên dịch test backend `BUG-SCRUM259-01`)**

---

## 1. Tổng quan kết quả kiểm thử (Test Cases)

| Chỉ số kiểm thử | Số lượng | Tỷ lệ (%) | Ghi chú |
| :--- | :---: | :---: | :--- |
| **Tổng số Test Cases thiết kế & thực thi** | **20** | **100%** | Bao phủ đầy đủ 5 nhóm yêu cầu của `SCRUM-259` |
| **PASS (Đạt yêu cầu)** | **12** | **60.0%** | Luồng hiển thị QR/mã, đếm ngược, copy, cấp mã 10 ký tự, retry 23505, JWT rewards/redeem đạt chuẩn |
| **FAIL (Không đạt — Có lỗi/gap mã nguồn)** | **8** | **40.0%** | Liên kết với 6 Bug có bằng chứng mã nguồn & automation test tái hiện |
| **BLOCKED** | **0** | **0%** | — |
| **NOT RUN** | **0** | **0%** | 20/20 test cases đã được rà soát mã nguồn và kiểm chứng bằng script |
| **Tổng số Bug phát hiện** | **6** | — | 1 Critical/Blocker, 3 High, 2 Medium ([bug-reports.md](bug-reports.md)) |

---

## 2. Kết quả thực thi Automated Tests thực tế

### 2.1. Kiểm tra nền trực tiếp trên `origin/dev` (`41c0795`) trước khi bổ sung script

| Bộ kiểm thử nền trên `origin/dev` | Trạng thái | Kết quả thực tế |
| :--- | :---: | :--- |
| Backend (`.\mvnw.cmd test "-Dtest=SurveyRewardIssuerTest,..."`) | **BUILD FAILURE** | **Lỗi biên dịch** tại `SurveyRewardIssuerTest.java:34,52`: `incompatible types: int cannot be converted to java.lang.Long` (do commit `064d9a8` sửa `SurveyRewardResult.value` từ `long` sang `Long` nhưng không cập nhật unit test) → ghi nhận **`BUG-SCRUM259-01`**. |
| Frontend (`m2_02_voucher_screen_test.dart`, `m1_04_feedback_screen_test.dart`, `m1_02_google_review_screen_test.dart`) | **PASS** | **14/14 tests passed** (riêng `m2_02_voucher_screen_test.dart` chỉ có 2 test case cơ bản). |

> **Ghi chú minh bạch kỹ thuật:** Trên nhánh `test/SCRUM-259-e6-2-voucher`, Tester **không chỉnh sửa bất kỳ tệp mã nguồn production nào** (`backend/src/main/**`, `frontend/lib/**`, `database/**` giữ nguyên 100% theo `origin/dev@41c0795`). Tester chỉ cập nhật tối thiểu 2 literal test (`1` → `1L`, `0` → `0L`) trong tệp test `SurveyRewardIssuerTest.java` để Maven biên dịch được nhằm chạy bộ kiểm thử tự động và hồi quy backend, đồng thời báo cáo đầy đủ lỗi biên dịch gốc tại `BUG-SCRUM259-01`.

### 2.2. Kết quả thực thi Automation Suites trên nhánh `test/SCRUM-259-e6-2-voucher`

| Hạng mục chạy | Tệp / Lệnh | Test chạy | Pass | Fail | Errors / Skipped | Trạng thái runner |
| :--- | :--- | :---: | :---: | :---: | :---: | :---: |
| **QA Backend mới (SCRUM-259)** | `VoucherE62SourceTest` (11) + `VoucherE62SecurityTest` (3) | **14** | **14** | 0 | 0 | `BUILD SUCCESS` |
| **QA Frontend mới (SCRUM-259)** | `test/scrum_259_voucher_source_test.dart` | **19** | **19** | 0 | 0 | `All tests passed!` |
| **Mục tiêu Voucher Backend** | 6 test class (`VoucherE62*`, `SurveyRewardIssuer`, `RewardService`, `VoucherRedemption`, `SurveyController`) | **40** | **40** | 0 | 0 | `BUILD SUCCESS` |
| **Mục tiêu Voucher Frontend** | 4 test file (`scrum_259_*`, `m2_02_*`, `m1_04_*`, `m1_02_*`) | **33** | **33** | 0 | 0 | `All tests passed!` |
| **Hồi quy toàn bộ Backend** | `cd backend; .\mvnw.cmd test` | **621** | **621** | 0 | 0 | `BUILD SUCCESS` |
| **Hồi quy toàn bộ Frontend** | `cd frontend; flutter test` | **374** | **374** | 0 | 0 | `All tests passed!` |

*(Các test case FAIL ở Mục 1 phản ánh lỗi/gap thật trong mã nguồn production & test gốc của Dev; trong script tự động, các ca lỗi được viết theo dạng assertion tái hiện chính xác defect để tạo bằng chứng tự động có thể chạy lại).*

---

## 3. Chi tiết kết quả theo từng Test Case

| Mã TC | Nhóm | Mô tả ngắn | Trạng thái | Tóm tắt kết quả thực tế / Mã Bug |
| :---: | :--- | :--- | :---: | :--- |
| `SRC-259-01` | Logic M2-02 | Hiển thị QR, mã voucher, mô tả 4 loại quà & điều kiện | **PASS** | Đủ QR payload, `SelectableText`, 4 loại quà, ẩn/hiện điều kiện đúng |
| `SRC-259-02` | Logic M2-02 | Đếm ngược `X ngày HH:mm:ss` / `HH:mm:ss`, hết hạn & hủy Timer | **PASS** | Chuyển định dạng và tự hủy `Timer` đúng mốc 0 và khi `dispose()` |
| `SRC-259-03` | Logic M2-02 | Sao chép mã voucher vào Clipboard | **PASS** | Ghi đúng mã vào Clipboard, hiện SnackBar xác nhận |
| `SRC-259-04` | Luồng nhận | Điều hướng mở M2-02 từ M1-02, M1-04, M1-06 | **PASS** | Cả 3 màn hình mở đúng `M202VoucherScreen`, không phụ thuộc số sao |
| `SRC-259-05` | Lưu voucher | Tính năng lưu ảnh/lưu máy & khôi phục voucher khi reload | **FAIL** | Thiếu chức năng lưu ảnh/tải voucher, thiếu route M2-02 & API tra cứu (`BUG-SCRUM259-04`) |
| `SRC-259-06` | Dữ liệu `vouchers` | Sinh `voucherId` ổn định, mã 10 ký tự chuẩn & cấp quà mọi số sao | **PASS** | `voucherId` deterministic từ `sessionId`, mã chuẩn loại bỏ `0/O/1/I` |
| `SRC-259-07` | Dữ liệu `vouchers` | Retry khi trùng mã (`23505`) tối đa 5 lần | **PASS** | Retry đúng với `23505`, dừng sau 5 lần, không retry lỗi quyền `42501` |
| `SRC-259-08` | Dữ liệu `vouchers` | Cấu trúc `INSERT INTO public.vouchers` và kiểm soát hạn/số lượng | **PASS** | Ghi đủ cột chuẩn (`REVIEW_REWARD`, `ACTIVE`), khóa `FOR UPDATE OF s, r` |
| `SRC-259-09` | Dữ liệu `vouchers` | Idempotency `IF FOUND` trong `issue_survey_reward` | **FAIL** | Trả `r.expires_at` thay vì `v.expires_at` thực tế và bỏ qua `v.status` (`BUG-SCRUM259-03`) |
| `SRC-259-10` | Quyền truy cập | Phân quyền RPC `issue_survey_reward` & cô lập `business_id` | **PASS** | Chỉ `service_role` được gọi; `JOIN rewards` theo đúng `s.business_id` |
| `SRC-259-11` | Quyền truy cập | JWT 401 cho API rewards/redemptions & kiểm tra cơ sở/chi nhánh | **PASS** | Chặn 401 khi không JWT; `redeem_voucher` kiểm tra chặt business & branch |
| `SRC-259-12` | Quyền truy cập | Bảo mật `/api/v1/surveys/session/{id}` & migration RLS `vouchers` | **FAIL** | Endpoint session công khai lộ `client_ip`/`user_agent`/`customer_id`; thiếu DDL/RLS `vouchers` trong repo và thiếu `branch_id` (`BUG-SCRUM259-06`) |
| `SRC-259-13` | Validation | Validation `sessionId == null` & xử lý `issued=false`/`empty` | **PASS** | Ném `IllegalArgumentException` đúng, trả `Optional.empty()` an toàn |
| `SRC-259-14` | Xử lý lỗi | Xử lý `SurveyRewardResult.value == null` khi `issued == true` | **FAIL** | Unbox `Long null -> long` trong `toDto()` gây `NullPointerException` (`BUG-SCRUM259-01`) |
| `SRC-259-15` | Xử lý lỗi | Xử lý ngoại lệ khi phát hành quà thất bại trong `submitRating()` | **FAIL** | Không `try/catch` quanh `award(session)` làm sập API rate dù đã lưu response (`BUG-SCRUM259-02`) |
| `SRC-259-16` | Validation UI | Hiển thị voucher không có hạn sử dụng (`expiresAt == null`) | **PASS** | Hiện `"Voucher không có hạn sử dụng."`, không tạo `Timer` |
| `SRC-259-17` | Xử lý lỗi UI | Trạng thái biên trên M2-02: mã rỗng, đã hết hạn, sai ngày | **FAIL** | Mã rỗng vẫn vẽ QR & copy; voucher hết hạn vẫn bật copy/QR; sai ngày tô màu vàng thường (`BUG-SCRUM259-05`) |
| `SRC-259-18` | Validation UI | Parse JSON `RewardOffer.fromJson` thiếu trường / `value == null` | **FAIL** | Gây `TypeError`, bị `SurveyApiService` nuốt và rơi sang local fallback mất dữ liệu (`BUG-SCRUM259-05`) |
| `SRC-259-19` | UI liên quan | Hiển thị/ẩn `RewardOfferCard` và định dạng ngày `dd/MM/yyyy` | **PASS** | Định dạng ngày đúng, ẩn sạch khi `rewardAward == null` |
| `SRC-259-20` | Unit Test code | Kiểm tra biên dịch & độ phủ unit test của task code | **FAIL** | `SurveyRewardIssuerTest.java` lỗi biên dịch trên `dev`; test M2-02 mới có 2 case cơ bản (`BUG-SCRUM259-01`) |

---

## 4. Danh mục 6 Bug phát hiện (Tóm tắt)

| Mã Bug | Mức độ | Mô-đun | Tóm tắt lỗi |
| :---: | :---: | :--- | :--- |
| **BUG-SCRUM259-01** | **Critical (Blocker)** | `SurveyRewardIssuerTest.java`, `SurveyRewardIssuer.java` | Commit `064d9a8` đổi `SurveyRewardResult.value` sang `Long` làm lỗi biên dịch toàn bộ Maven test (`1`/`0` thay vì `1L`/`0L`) và tạo rủi ro `NullPointerException` trong `toDto()` khi `value == null`. |
| **BUG-SCRUM259-02** | **High** | `SurveyServiceImpl.java` (dòng 228–230) | Không bắt ngoại lệ quanh `surveyRewardIssuer.award(session)` khiến lỗi cấp quà làm sập toàn bộ API `POST /api/v1/surveys/rate` dù `survey_sessions` và `survey_responses` đã ghi thành công. |
| **BUG-SCRUM259-03** | **High** | `database/n6_e6_1_reward_issuance.sql` (dòng 68–84) | Nhánh idempotency `IF FOUND` chỉ lấy `code` từ `public.vouchers`, trả sai `expiresAt` (lấy `r.expires_at` thay vì `v.expires_at`) và bỏ qua trạng thái `v.status` (`USED`/`EXPIRED`). |
| **BUG-SCRUM259-04** | **High** | `m2_02_voucher_screen.dart`, `router.dart`, `SurveyController.java` | Màn M2-02 thiếu tính năng **lưu voucher** (tải ảnh QR/lưu thiết bị) và không có route/API khôi phục voucher khi khách tải lại trang (F5 mất trắng voucher). |
| **BUG-SCRUM259-05** | **Medium** | `m2_02_voucher_screen.dart`, `reward_offer_model.dart` | Thiếu xử lý biên trên M2-02 (`voucherCode` rỗng vẫn vẽ QR & copy, hết hạn vẫn bật nút copy, `expiresAt` sai định dạng dùng màu vàng thường) và `RewardOffer.fromJson` thiếu null-safety gây `TypeError` đẩy client về local fallback. |
| **BUG-SCRUM259-06** | **Medium (Security)** | `SecurityConfig.java`, `SurveyController.java`, `database/` | `GET /api/v1/surveys/session/{sessionId}` mở công khai không JWT làm lộ `client_ip`, `user_agent`, `customer_id`; thư mục `database/` thiếu migration DDL & chính sách RLS tường minh cho `public.vouchers` và chưa ghi `branch_id` phát hành. |

Chi tiết bước tái hiện, bằng chứng và hướng khắc phục xem tại [bug-reports.md](bug-reports.md).

---

## 5. Giới hạn kiểm thử (Testing Limitations)

- Kiểm thử mã nguồn (`qa-wb`) được thực hiện bằng mock repository, MockMvc và phân tích tĩnh migration SQL trên nhánh `dev`; chưa thực thi truy vấn trực tiếp trên instance PostgreSQL/Supabase thật để đo kiểm chính sách RLS được cấu hình thủ công trên Dashboard.
- Quét mã QR từ màn M2-02 bằng camera thật trên màn thu ngân M2-08 (`SCRUM-260`) thuộc phạm vi kiểm thử tích hợp/chức năng hộp đen và E6.3.

---

## 6. Kết luận & Đề xuất

- **Kết luận:** Màn hình hiển thị mã voucher/QR/đếm ngược cơ bản (`M202VoucherScreen`) và luồng phát hành quà theo cơ sở hoạt động đúng ở kịch bản chuẩn (**12/20 TC PASS**). Tuy nhiên, vẫn còn **8/20 TC FAIL** và **6 Bug đã xác nhận**, trong đó `BUG-SCRUM259-01` đang làm gãy build test backend trên nhánh `dev`.
- **Đề xuất:** Chuyển 6 bug trên sang Jira gắn cho Dev khắc phục (ưu tiên xử lý ngay `BUG-SCRUM259-01`, `BUG-SCRUM259-02`, `BUG-SCRUM259-03`, `BUG-SCRUM259-04`), sau đó QA thực hiện kiểm thử lại (Retest) trước khi nghiệm thu hoàn tất Story `SCRUM-138` (E6.2).
