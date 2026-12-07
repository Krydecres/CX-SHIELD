# Test Cases — SCRUM-259: [E6.2] Kiểm thử mã nguồn màn nhận và lưu voucher

- **Jira Ticket:** `SCRUM-259`
- **Story cha:** `SCRUM-138` (`[E6.2] Màn hình Nhận & Lưu voucher`)
- **Task code đối ứng:** `SCRUM-258` (`feat: add M2-02 voucher screen and countdown flow`, commit `7230ef5`, kế thừa luồng cấp quà `SCRUM-257` commit `202f789` & bản vá `064d9a8`)
- **Người thực hiện:** Dong Gun Lê Ngô (QA White-box)
- **Nhánh gốc kiểm thử:** `origin/dev` (commit `41c0795`)
- **Nhánh chứa tài liệu & script kiểm thử:** `test/SCRUM-259-e6-2-voucher`
- **Ngày thực hiện:** 07/12/2026

---

## 1. Phạm vi kiểm thử mã nguồn (White-box Scope)

1. **Frontend (Flutter):**
   - `frontend/lib/screens/m2_02_voucher_screen.dart`
   - `frontend/lib/core/widgets/reward_offer_card.dart`
   - `frontend/lib/core/models/reward_offer_model.dart`
   - `frontend/lib/core/models/rate_result_model.dart`
   - `frontend/lib/screens/m1_02_google_review_screen.dart`, `m1_04_feedback_screen.dart`, `m1_06_thank_you_screen.dart`
   - `frontend/lib/app/router.dart`
   - `frontend/lib/core/services/survey_api_service.dart`
2. **Backend (Spring Boot / Java 21):**
   - `backend/src/main/java/com/cxshield/backend/reward/SurveyRewardIssuer.java`
   - `backend/src/main/java/com/cxshield/backend/reward/SurveyRewardRepository.java`
   - `backend/src/main/java/com/cxshield/backend/reward/dto/RewardAwardDto.java`
   - `backend/src/main/java/com/cxshield/backend/service/impl/SurveyServiceImpl.java`
   - `backend/src/main/java/com/cxshield/backend/controller/SurveyController.java`
   - `backend/src/main/java/com/cxshield/backend/reward/RewardController.java`, `RewardService.java`, `VoucherRedemptionController.java`, `VoucherRedemptionService.java`
   - `backend/src/main/java/com/cxshield/backend/config/SecurityConfig.java`
3. **Database / Migration SQL:**
   - `database/n6_e6_1_reward_issuance.sql`
   - `database/n6_e6_3_voucher_redemptions.sql`
4. **Unit Test hiện có của task code:**
   - `frontend/test/m2_02_voucher_screen_test.dart`
   - `frontend/test/m1_04_feedback_screen_test.dart`
   - `backend/src/test/java/com/cxshield/backend/reward/SurveyRewardIssuerTest.java`
   - `backend/src/test/java/com/cxshield/backend/SurveyControllerTest.java`

---

## 2. Danh sách chi tiết 20 Test Cases

### Nhóm A: Logic xử lý màn hình M2-02 & Luồng nhận/lưu voucher (Frontend)

| Mã TC | Tên Test Case & Hạng mục | Đầu vào / Điều kiện kiểm tra | Kết quả mong đợi | Kết quả thực tế | Trạng thái | Script / Bug liên kết |
| :---: | :--- | :--- | :--- | :--- | :---: | :--- |
| **SRC-259-01** | Hiển thị mã voucher, QR code, mô tả 4 loại quà và điều kiện áp dụng | Render `M202VoucherScreen` với các loại `DISCOUNT_PERCENT`, `FREE_ITEM`, `GIFT`, `DISCOUNT_AMOUNT`, `CUSTOM_TYPE`; `conditions` có dữ liệu và khoảng trắng | Hiện đúng `SelectableText`, `QrImageView` mang đúng payload `voucherCode`, đúng mô tả theo loại, ẩn điều kiện khi trắng, hiện thông điệp không cần đánh giá Google | Hiển thị đầy đủ và chính xác cả 4 loại quà, QR, điều kiện và thông điệp tuân thủ Google | **PASS** | `scrum_259_voucher_source_test.dart` |
| **SRC-259-02** | Đồng hồ đếm ngược hiệu lực voucher và hủy `Timer` an toàn | `expiresAt` > 24h (`2 ngày 03:04:05`), nhảy về < 24h (`00:00:59`), chạm `0s`, và unmount widget trước khi hết hạn | Format `X ngày HH:mm:ss` khi >= 24h, `HH:mm:ss` khi < 24h, chuyển `"Voucher đã hết hạn."` đúng mốc 0, không rò rỉ `Timer` khi hết hạn hoặc `dispose()` | Đếm ngược đúng từng giây, chuyển trạng thái hết hạn chính xác và hủy `Timer` sạch sẽ | **PASS** | `scrum_259_voucher_source_test.dart` |
| **SRC-259-03** | Sao chép mã voucher vào Clipboard | Bấm nút `"Sao chép mã voucher"` với mã `CX-COPY-77` | Ghi chính xác `"CX-COPY-77"` vào `Clipboard.setData` và hiển thị SnackBar `"Đã sao chép mã voucher."` | Clipboard nhận đúng `"CX-COPY-77"`, SnackBar hiển thị đúng thông báo | **PASS** | `scrum_259_voucher_source_test.dart` |
| **SRC-259-04** | Điều hướng mở M2-02 từ M1-02 (4–5 sao), M1-04 (1–3 sao), M1-06 | Bấm `"Mở voucher (M2-02)"` trên `M102GoogleReviewScreen` (5 sao), `M104FeedbackScreen` (2 sao), `M106ThankYouScreen` (3 sao) | Cả 3 màn hình đều điều hướng sang `M202VoucherScreen` truyền đúng `RewardOffer`, không phân biệt số sao | Điều hướng thành công ở cả 3 điểm, hiển thị đúng mã `CX-FLOW-20` | **PASS** | `scrum_259_voucher_source_test.dart` |
| **SRC-259-05** | Tính năng **Lưu voucher** (tải ảnh/lưu máy) và khôi phục khi tải lại trang | Rà soát `M202VoucherScreen`, `router.dart`, `SurveyController.java`; kiểm tra nút Lưu/Tải ảnh và truy cập route `/voucher/...`, `/m2-02` khi chưa đăng nhập | Màn hình nhận & **lưu** voucher phải cho phép khách lưu ảnh QR/voucher hoặc mở lại voucher sau khi reload/thoát trang | Chỉ có nút sao chép mã text; không có nút tải/lưu ảnh hay lưu local; `GoRouter` đẩy `/voucher`, `/m2-02` về `/login`; không có API tra cứu lại voucher | **FAIL** | `scrum_259_voucher_source_test.dart` · **BUG-SCRUM259-04** |

---

### Nhóm B: Logic xử lý & Dữ liệu ghi vào bảng `vouchers` (Backend + SQL)

| Mã TC | Tên Test Case & Hạng mục | Đầu vào / Điều kiện kiểm tra | Kết quả mong đợi | Kết quả thực tế | Trạng thái | Script / Bug liên kết |
| :---: | :--- | :--- | :--- | :--- | :---: | :--- |
| **SRC-259-06** | Sinh `voucherId` ổn định, mã 10 ký tự chuẩn và cấp quà không phụ thuộc số sao | Gọi `SurveyRewardIssuer.award(session)` và `SurveyServiceImpl.submitRating()` với 5 sao và 2 sao | `voucherId` sinh deterministically từ `sessionId`; mã 10 ký tự không chứa `0/O/1/I`; cả 5 sao (M1-02) và 2 sao (M1-04) đều nhận `RewardAwardDto` | Sinh `voucherId` ổn định, mã đúng regex `[ABCDEFGHJKLMNPQRSTUVWXYZ23456789]{10}`, cấp quà đồng đều cho cả 5 sao và 2 sao | **PASS** | `VoucherE62SourceTest.java` |
| **SRC-259-07** | Xử lý trùng mã voucher (`23505`) bằng cơ chế retry tối đa 5 lần | Mock `SurveyRewardRepository.issue()` ném `SupabaseException(409, "23505")` 2 lần rồi thành công; ném 5 lần liên tiếp; ném lỗi `42501` | Retry sinh mã mới tối đa 5 lần khi lỗi `23505`; ném lại lỗi sau lần thứ 5; không retry lỗi khác (`42501`) | Retry đúng 3 lần ở case 2 lỗi, dừng đúng lần 5 khi trùng liên tiếp, ném ngay lần 1 với `42501` | **PASS** | `VoucherE62SourceTest.java` |
| **SRC-259-08** | Cấu trúc ghi dữ liệu vào `public.vouchers` và ràng buộc giới hạn trong SQL | Rà soát `database/n6_e6_1_reward_issuance.sql` | Ghi đủ `id, code, reward_id, customer_id, source='REVIEW_REWARD', status='ACTIVE', expires_at`; chỉ cấp khi `s.status='COMPLETED'`; khóa `FOR UPDATE OF s, r`; kiểm tra hết hạn và `quantity_limit` | Tất cả cột ghi vào `public.vouchers` và điều kiện khóa/kiểm soát số lượng/hạn dùng đều đầy đủ | **PASS** | `VoucherE62SourceTest.java` |
| **SRC-259-09** | Tính bất biến dữ liệu (Idempotency) khi gọi lại `issue_survey_reward` | Rà soát nhánh `IF FOUND` trên `public.vouchers` dòng 68–84 trong `n6_e6_1_reward_issuance.sql` | Khi voucher đã tồn tại cho `p_voucher_id`, phải trả đúng `expires_at` đã ghi trong `public.vouchers` và kiểm tra trạng thái `v.status` (không trả `issued: true` nếu đã `USED`/`EXPIRED`) | Chỉ `SELECT code INTO v_existing_code` từ `public.vouchers`, trả về `r.expires_at` hiện tại của bảng `rewards` thay vì `v.expires_at` thực tế và bỏ qua `v.status` | **FAIL** | `VoucherE62SourceTest.java` · **BUG-SCRUM259-03** |

---

### Nhóm C: Quyền truy cập theo cơ sở / chi nhánh & Bảo mật (Access Control)

| Mã TC | Tên Test Case & Hạng mục | Đầu vào / Điều kiện kiểm tra | Kết quả mong đợi | Kết quả thực tế | Trạng thái | Script / Bug liên kết |
| :---: | :--- | :--- | :--- | :--- | :---: | :--- |
| **SRC-259-10** | Quyền thực thi RPC `issue_survey_reward` và cô lập theo `business_id` | Rà soát `GRANT/REVOKE` và câu truy vấn `JOIN` trong `n6_e6_1_reward_issuance.sql` | Thu hồi quyền khỏi `PUBLIC, anon, authenticated`, chỉ cấp `EXECUTE` cho `service_role`; `JOIN public.rewards r ON r.business_id = s.business_id` | Đạt chuẩn: `REVOKE ALL ... FROM PUBLIC, anon, authenticated`, `GRANT ... TO service_role`, JOIN đúng `business_id` | **PASS** | `VoucherE62SourceTest.java` |
| **SRC-259-11** | Xác thực JWT & phân quyền cơ sở/chi nhánh cho API rewards và đổi voucher | Gửi request không JWT tới `/api/v1/businesses/{id}/rewards` (`GET/POST/PUT`) và `/voucher-redemptions` (`POST`); kiểm tra JWT hợp lệ & RPC `redeem_voucher` | Từ chối không JWT với HTTP 401; chuyển đúng JWT khi đã xác thực; `redeem_voucher` kiểm tra `has_business_role`, `has_branch_access`, `b.business_id = p_business_id`, `r.business_id = p_business_id` | Tất cả 4 endpoint trả HTTP 401 khi thiếu JWT; chuyển đúng token khi hợp lệ; SQL kiểm tra đầy đủ quyền cơ sở & chi nhánh | **PASS** | `VoucherE62SecurityTest.java` |
| **SRC-259-12** | Kiểm soát truy cập endpoint phiên khảo sát công khai & RLS bảng `vouchers` | Gọi `GET /api/v1/surveys/session/{sessionId}` không JWT; rà soát toàn bộ `database/*.sql` tìm DDL/RLS của `public.vouchers` và cột `branch_id` | Không để lộ thông tin nội bộ phiên (`client_ip`, `user_agent`, `customer_id`) qua endpoint không xác thực; repo phải có script bật RLS rõ ràng cho `public.vouchers` và ghi nhận phạm vi chi nhánh nếu cần | `GET /api/v1/surveys/session/{id}` mở công khai (`permitAll`) trả HTTP 200 lộ `client_ip`, `user_agent`, `customer_id`, `business_id`, `branch_id`; repo thiếu migration `ENABLE ROW LEVEL SECURITY` / policy cho `public.vouchers`; `vouchers` không lưu `branch_id` phát hành | **FAIL** | `VoucherE62SecurityTest.java`, `VoucherE62SourceTest.java` · **BUG-SCRUM259-06** |

---

### Nhóm D: Kiểm tra dữ liệu đầu vào & Xử lý lỗi (Input Validation & Error Handling)

| Mã TC | Tên Test Case & Hạng mục | Đầu vào / Điều kiện kiểm tra | Kết quả mong đợi | Kết quả thực tế | Trạng thái | Script / Bug liên kết |
| :---: | :--- | :--- | :--- | :--- | :---: | :--- |
| **SRC-259-13** | Validation đầu vào & trạng thái không phát hành trong `SurveyRewardIssuer` | `session.getId() == null`; RPC trả `issued=false`; RPC trả `Optional.empty()` | `sessionId == null` ném `IllegalArgumentException`; `issued=false` hoặc `empty` trả `Optional.empty()` an toàn | Xử lý đúng cả 3 nhánh, thông báo lỗi rõ ràng | **PASS** | `VoucherE62SourceTest.java` |
| **SRC-259-14** | Xử lý `SurveyRewardResult.value == null` khi `issued == true` | Mock RPC trả `SurveyRewardResult(true, rewardId, ..., value=null, ...)` | Không gây `NullPointerException`; kiểm tra null hoặc trả lỗi dữ liệu có kiểm soát | `SurveyRewardIssuer.toDto()` unbox `Long null` sang primitive `long` → ném `NullPointerException` trực tiếp | **FAIL** | `VoucherE62SourceTest.java` · **BUG-SCRUM259-01** |
| **SRC-259-15** | Xử lý lỗi khi phát hành voucher thất bại trong `SurveyServiceImpl.submitRating()` | Mock `SurveyRewardRepository.issue()` ném `SupabaseException(500, "42883", ...)` khi gọi `submitRating()` | Lỗi phát hành quà phụ trợ không được làm hỏng kết quả đánh giá sao đã lưu (nên bắt lỗi, log cảnh báo và trả `rewardAward = null`) | Không có `try/catch`; toàn bộ `submitRating()` ném `SupabaseException` (HTTP 502) dù `survey_sessions` đã đổi `COMPLETED` và `survey_responses` đã ghi | **FAIL** | `VoucherE62SourceTest.java` · **BUG-SCRUM259-02** |
| **SRC-259-16** | Xử lý `expiresAt == null` (voucher không có hạn sử dụng) trên M2-02 | Render `M202VoucherScreen` với `expiresAt: null` | Hiển thị `"Voucher không có hạn sử dụng."`, không tạo `Timer`, không lỗi sau 5s | Hiển thị chính xác, không phát sinh timer hay exception | **PASS** | `scrum_259_voucher_source_test.dart` |
| **SRC-259-17** | Xử lý biên trên M2-02: `voucherCode` rỗng, voucher đã hết hạn, `expiresAt` sai định dạng | Render M2-02 lần lượt với `voucherCode: ""`, `expiresAt` trong quá khứ, và `expiresAt: "invalid-iso-date"` | Chặn hiển thị QR/sao chép khi `voucherCode` rỗng; làm mờ/vô hiệu hóa thao tác khi voucher đã hết hạn; tô màu đỏ lỗi khi `expiresAt` sai định dạng | `voucherCode` rỗng vẫn vẽ QR & copy chuỗi rỗng báo thành công; voucher hết hạn vẫn bật nút sao chép & QR rõ; `expiresAt` sai định dạng dùng màu vàng thường (`0xFF92400E`) thay vì đỏ lỗi | **FAIL** | `scrum_259_voucher_source_test.dart` · **BUG-SCRUM259-05** |
| **SRC-259-18** | Parse JSON `RewardOffer.fromJson` / `RateResultModel.fromJson` khi thiếu trường hoặc `value == null` | Gọi `RewardOffer.fromJson` thiếu `voucherCode` hoặc `value: null`; gọi `SurveyApiService.submitRating` nhận HTTP 200 có `rewardAward.value = null` | Bỏ qua an toàn `rewardAward` lỗi hoặc báo lỗi rõ ràng, không làm mất `responseId` thật của phiên đánh giá | `RewardOffer.fromJson` ném `TypeError`; `SurveyApiService.submitRating` nuốt lỗi trong `catch (_)` và rơi sang local fallback (`local-...`), mất toàn bộ response thật và voucher | **FAIL** | `scrum_259_voucher_source_test.dart` · **BUG-SCRUM259-05** |
| **SRC-259-19** | Hiển thị/ẩn `RewardOfferCard` trên M1-02, M1-04, M1-06 và định dạng ngày `dd/MM/yyyy` | Render `RewardOfferCard` có `conditions` + `expiresAt`; render M1-02 và M1-06 khi `rewardAward == null` | Định dạng đúng `dd/MM/yyyy`, hiển thị đủ điều kiện; ẩn sạch `RewardOfferCard` khi `rewardAward == null` | Hoạt động chính xác, không phát sinh lỗi null | **PASS** | `scrum_259_voucher_source_test.dart` |

---

### Nhóm E: Kiểm tra Unit Test của Task Code (`SCRUM-258` & liên quan)

| Mã TC | Tên Test Case & Hạng mục | Đầu vào / Điều kiện kiểm tra | Kết quả mong đợi | Kết quả thực tế | Trạng thái | Script / Bug liên kết |
| :---: | :--- | :--- | :--- | :--- | :---: | :--- |
| **SRC-259-20** | Khả năng biên dịch, thực thi và độ phủ unit test trên nhánh `origin/dev` (`41c0795`) | Chạy `.\mvnw.cmd test` và `flutter test test/m2_02_voucher_screen_test.dart` trực tiếp trên `origin/dev@41c0795` | Tất cả unit test hiện có phải biên dịch & PASS; độ phủ bao quát các luồng chính và biên của M2-02 | Frontend `m2_02_voucher_screen_test.dart` chạy 2/2 PASS nhưng độ phủ hẹp (chưa test copy, lỗi định dạng ngày, 4 loại quà, luồng M1-02/M1-06); Backend `SurveyRewardIssuerTest.java` **LỖI BIÊN DỊCH** dòng 34 & 52 (`int cannot be converted to java.lang.Long`) do commit `064d9a8` làm gãy toàn bộ Maven test | **FAIL** | Baseline Maven log · **BUG-SCRUM259-01** |

---

## 3. Tóm tắt thống kê

- **Tổng số Test Cases:** `20`
- **PASS:** `12` (`60.0%`)
- **FAIL:** `8` (`40.0%`)
- **BLOCKED:** `0` (`0%`)
- **NOT RUN:** `0` (`0%`)
- **Tổng số Bug phát hiện:** `6` (`BUG-SCRUM259-01` đến `BUG-SCRUM259-06`) — xem chi tiết tại [bug-reports.md](bug-reports.md).
