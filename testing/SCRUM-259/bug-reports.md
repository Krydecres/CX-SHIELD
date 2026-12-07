# Báo cáo Lỗi (Bug Reports) — SCRUM-259: [E6.2] Kiểm thử mã nguồn màn nhận và lưu voucher

- **Jira Ticket kiểm thử:** `SCRUM-259` (Story cha: `SCRUM-138` · Task code: `SCRUM-258`)
- **Nhánh phát hiện lỗi:** `origin/dev` (commit `41c0795`)
- **Người báo cáo:** Dong Gun Lê Ngô (QA White-box)
- **Ngày ghi nhận:** `07/12/2026`

---

## Tổng hợp danh sách Bug

| Mã Bug | Mức độ | Ưu tiên | Trạng thái | Thành phần bị ảnh hưởng |
| :---: | :---: | :---: | :---: | :--- |
| **BUG-SCRUM259-01** | Critical (Blocker) | P0 | CONFIRMED | `SurveyRewardIssuerTest.java`, `SurveyRewardIssuer.java`, `SurveyRewardRepository.java` |
| **BUG-SCRUM259-02** | High | P1 | CONFIRMED | `SurveyServiceImpl.java` |
| **BUG-SCRUM259-03** | High | P1 | CONFIRMED | `database/n6_e6_1_reward_issuance.sql` |
| **BUG-SCRUM259-04** | High | P1 | CONFIRMED | `m2_02_voucher_screen.dart`, `router.dart`, `SurveyController.java` |
| **BUG-SCRUM259-05** | Medium | P2 | CONFIRMED | `m2_02_voucher_screen.dart`, `reward_offer_model.dart` |
| **BUG-SCRUM259-06** | Medium (Security) | P2 | CONFIRMED | `SecurityConfig.java`, `SurveyController.java`, `database/` |

---

## Chi tiết từng Bug

### BUG-SCRUM259-01: Lỗi biên dịch `SurveyRewardIssuerTest.java` làm gãy toàn bộ Maven test backend và rủi ro `NullPointerException` trong `SurveyRewardIssuer.toDto()`

- **Mức độ nghiêm trọng:** Critical (Blocker)
- **Ưu tiên:** P0 (Cần sửa ngay để khôi phục build test trên nhánh `dev`)
- **Trạng thái:** `CONFIRMED`
- **Test Case liên quan:** `SRC-259-20`, `SRC-259-14`
- **Vị trí mã nguồn:**
  - `backend/src/main/java/com/cxshield/backend/reward/SurveyRewardRepository.java` (dòng 31 — commit `064d9a8`)
  - `backend/src/test/java/com/cxshield/backend/reward/SurveyRewardIssuerTest.java` (dòng 34 & 52)
  - `backend/src/main/java/com/cxshield/backend/reward/SurveyRewardIssuer.java` (dòng 63–66)
- **Mô tả chi tiết:**
  1. Commit `064d9a8` (`fix lỗi rate`) đổi trường `value` của record `SurveyRewardResult` từ primitive `long` sang boxed `Long` để tránh lỗi deserialize khi RPC trả `{"issued": false}`. Tuy nhiên, `SurveyRewardIssuerTest.java` vẫn truyền literal `int` (`1` và `0`) nên Java không biên dịch được, làm sập toàn bộ lệnh `.\mvnw.cmd test` trên nhánh `dev`.
  2. Cùng nguyên nhân gốc đó, hàm `SurveyRewardIssuer.toDto()` (dòng 64) truyền `result.value()` (kiểu `Long`, có thể `null`) vào constructor `RewardAwardDto(..., long value, ...)`. Nếu RPC trả `issued = true` kèm `value = null`, quá trình auto-unboxing sẽ ném `NullPointerException`.
- **Bước tái hiện:**
  1. Checkout `origin/dev` tại commit `41c0795`.
  2. Chạy `cd backend; .\mvnw.cmd test "-Dtest=SurveyRewardIssuerTest"`.
  3. Chạy `VoucherE62SourceTest.testNullValueWhenIssuedTrueThrowsNullPointerException`.
- **Kết quả thực tế (Log thật từ `origin/dev@41c0795`):**
  ```text
  [ERROR] /D:/CX-SHIELD/backend/src/test/java/com/cxshield/backend/reward/SurveyRewardIssuerTest.java:[34,113] incompatible types: int cannot be converted to java.lang.Long
  [ERROR] /D:/CX-SHIELD/backend/src/test/java/com/cxshield/backend/reward/SurveyRewardIssuerTest.java:[52,97] incompatible types: int cannot be converted to java.lang.Long
  [ERROR] BUILD FAILURE
  ```
  Và khi `issued = true, value = null`, `SurveyRewardIssuer.award()` ném `NullPointerException`.
- **Kết quả mong đợi:**
  - `SurveyRewardIssuerTest.java` sử dụng `1L` và `null`/`0L` để biên dịch & PASS.
  - `SurveyRewardIssuer.toDto()` kiểm tra null cho `result.value()` (ví dụ `result.value() != null ? result.value() : 0L` hoặc đổi `RewardAwardDto.value` sang `Long` kèm kiểm tra hợp lệ).

---

### BUG-SCRUM259-02: `SurveyServiceImpl.submitRating()` không bắt ngoại lệ từ `SurveyRewardIssuer.award()`, làm sập toàn bộ API đánh giá sao

- **Mức độ nghiêm trọng:** High
- **Ưu tiên:** P1
- **Trạng thái:** `CONFIRMED`
- **Test Case liên quan:** `SRC-259-15`
- **Vị trí mã nguồn:**
  - `backend/src/main/java/com/cxshield/backend/service/impl/SurveyServiceImpl.java` (dòng 228–230)
- **Mô tả chi tiết:**
  - Sau khi đã cập nhật `survey_sessions.status = 'COMPLETED'` (dòng 182–185) và lưu `survey_responses` vào Supabase (dòng 188–195), `submitRating()` gọi thẳng `surveyRewardIssuer.award(session)` mà không bọc `try/catch`.
  - Nếu RPC `issue_survey_reward` gặp sự cố (chưa chạy migration `n6_e6_1_reward_issuance.sql`, lỗi Supabase tạm thời, hoặc cạn 5 lần retry trùng mã), toàn bộ request `POST /api/v1/surveys/rate` trả HTTP 502/500.
  - Ở Flutter (`SurveyApiService.submitRating`), khi nhận mã != 200, client rơi vào local fallback (`responseId = local-...`), làm khách mất liên kết phản hồi thật và làm sai lệch dữ liệu khi khách gửi góp ý tiếp ở M1-04.
- **Bằng chứng automation:**
  - `VoucherE62SourceTest.testSubmitRatingFailsEntireRequestWhenRewardIssuanceThrows` xác nhận `submitRating()` ném `SupabaseException` trong khi `sessionStore.status == "COMPLETED"` và `responseStore.size() == 1`.
- **Kết quả mong đợi:**
  - Bọc `surveyRewardIssuer.award(session)` trong `try/catch (RuntimeException ex)`, ghi log `WARN`/`ERROR` đầy đủ và vẫn trả về `RateResultDto` thành công với `rewardAward = null` để không làm gián đoạn luồng đánh giá chính.

---

### BUG-SCRUM259-03: Nhánh idempotency trong RPC `issue_survey_reward` trả sai `expiresAt` và bỏ qua trạng thái `status` của voucher đã tồn tại

- **Mức độ nghiêm trọng:** High
- **Ưu tiên:** P1
- **Trạng thái:** `CONFIRMED`
- **Test Case liên quan:** `SRC-259-09`
- **Vị trí mã nguồn:**
  - `database/n6_e6_1_reward_issuance.sql` (dòng 68–84)
- **Mô tả chi tiết:**
  ```sql
  SELECT code
    INTO v_existing_code
    FROM public.vouchers
   WHERE id = p_voucher_id;

  IF FOUND THEN
    RETURN jsonb_build_object(
      'issued', true,
      ...,
      'expiresAt', v_expires_at,
      'voucherCode', v_existing_code
    );
  END IF;
  ```
  - Khi cùng một `session_id` gọi lại `issue_survey_reward` (ví dụ khách bấm quay lại M1-01 chọn lại sao), truy vấn trên `public.vouchers` chỉ lấy cột `code` mà **không lấy `v.expires_at` và `v.status`**.
  - Do đó:
    1. Nếu chủ cơ sở đã sửa `rewards.expires_at` sau khi voucher được phát hành, API trả về hạn mới của bảng `rewards` thay vì hạn thực tế lưu trên bản ghi `public.vouchers` (khiến đếm ngược trên M2-02 sai lệch với hạn kiểm tra lúc thu ngân đổi ở M2-08!).
    2. Nếu voucher của phiên đó đã đổi (`status = 'USED'`) hoặc đã hết hạn (`status = 'EXPIRED'`), hàm vẫn trả `issued: true` như voucher còn hiệu lực.
- **Bằng chứng automation:**
  - `VoucherE62SourceTest.testSqlIdempotencyBranchReturnsRewardExpiryInsteadOfVoucherExpiryAndIgnoresStatus`.
- **Kết quả mong đợi:**
  - `SELECT code, expires_at, status INTO v_existing_code, v_existing_expires_at, v_existing_status FROM public.vouchers WHERE id = p_voucher_id;`, trả đúng `v_existing_expires_at` và trả thêm trường trạng thái (hoặc `issued: false` / trạng thái rõ ràng nếu đã `USED`/`EXPIRED`).

---

### BUG-SCRUM259-04: Màn hình M2-02 thiếu tính năng "Lưu voucher" và không thể khôi phục voucher khi khách tải lại trang

- **Mức độ nghiêm trọng:** High
- **Ưu tiên:** P1
- **Trạng thái:** `CONFIRMED`
- **Test Case liên quan:** `SRC-259-05`
- **Vị trí mã nguồn:**
  - `frontend/lib/screens/m2_02_voucher_screen.dart` (toàn bộ tệp, dòng 1–206)
  - `frontend/lib/app/router.dart` (dòng 54–106)
  - `backend/src/main/java/com/cxshield/backend/controller/SurveyController.java`
- **Mô tả chi tiết:**
  - Theo Story cha `SCRUM-138` (`[E6.2] Màn hình Nhận & Lưu voucher`) và nhiệm vụ `SCRUM-259`, người dùng cần có khả năng **nhận và lưu** voucher để mang ra quầy thu ngân đổi quà (đặc biệt với voucher dùng cho lần mua tiếp theo có hạn nhiều ngày).
  - Thực tế mã nguồn hiện tại:
    1. `M202VoucherScreen` chỉ có duy nhất 1 nút hành động là `"Sao chép mã voucher"` (copy text vào clipboard), **hoàn toàn không có tính năng tải/lưu ảnh QR voucher về thiết bị**, cũng không lưu cục bộ vào `SharedPreferences`/localStorage.
    2. `GoRouter` không có route công khai cho `/voucher` hoặc `/m2-02` (`sessionRedirect` tự đẩy khách chưa đăng nhập sang `/login`).
    3. Backend không có endpoint công khai để khôi phục voucher theo `sessionId` (hoặc token phiên). Nếu khách vô tình tải lại trình duyệt (F5) trên Flutter Web sau khi quét QR, khách **mất hoàn toàn mã voucher và QR** không thể xem lại.
- **Bằng chứng automation:**
  - `scrum_259_voucher_source_test.dart` nhóm `SRC-259-05`.
- **Kết quả mong đợi:**
  - Bổ sung nút **Lưu ảnh voucher (PNG)** (chụp `RepaintBoundary` của thẻ voucher/QR tải xuống hoặc lưu thư viện ảnh) và/hoặc lưu mã voucher gần nhất vào `SharedPreferences` / hỗ trợ mở lại qua route công khai.

---

### BUG-SCRUM259-05: Thiếu kiểm tra dữ liệu biên trên `M202VoucherScreen` và thiếu null-safety trong `RewardOffer.fromJson`

- **Mức độ nghiêm trọng:** Medium
- **Ưu tiên:** P2
- **Trạng thái:** `CONFIRMED`
- **Test Case liên quan:** `SRC-259-17`, `SRC-259-18`
- **Vị trí mã nguồn:**
  - `frontend/lib/screens/m2_02_voucher_screen.dart` (dòng 62–67, 108–157)
  - `frontend/lib/core/models/reward_offer_model.dart` (dòng 12–20)
- **Mô tả chi tiết:**
  1. **`voucherCode` rỗng (`""` / `"   "`):** `M202VoucherScreen` không kiểm tra rỗng → vẫn render `QrImageView(data: "")` và vẫn cho bấm `"Sao chép mã voucher"` rồi báo `"Đã sao chép mã voucher."` dù clipboard nhận chuỗi rỗng.
  2. **Voucher đã hết hạn (`expired == true`):** `QrImageView` vẫn hiển thị bình thường không làm mờ/gắn nhãn hết hạn, nút `"Sao chép mã voucher"` vẫn ở trạng thái enabled (`onPressed != null`).
  3. **`expiresAt` sai định dạng ISO-8601 (`_expiryInvalid == true`):** Hiển thị dòng `"Không đọc được hạn sử dụng của voucher."` nhưng hộp và màu chữ vẫn là màu vàng cam thông thường (`0xFFFFFBEB` / `0xFF92400E`) thay vì màu đỏ lỗi (`0xFFFEF2F2` / `0xFFB91C1C`) do chỉ xét `expired` tại dòng 141 & 148.
  4. **`RewardOffer.fromJson` thiếu null-safety:** Dùng ép kiểu cứng (`as String`, `(json['value'] as num).toInt()`). Nếu backend trả `value: null` hoặc thiếu bất kỳ trường bắt buộc nào trong `rewardAward`, `RateResultModel.fromJson` ném `TypeError`, khiến `SurveyApiService.submitRating` bắt trong `catch (_)` và rơi về local fallback (`responseId: 'local-...'`), làm mất cả kết quả đánh giá lẫn voucher.
- **Bằng chứng automation:**
  - `scrum_259_voucher_source_test.dart` nhóm `SRC-259-17` và `SRC-259-18`.
- **Kết quả mong đợi:**
  - Chặn vẽ QR/disable nút sao chép khi `voucherCode.trim().isEmpty` hoặc `expired == true`; tô màu cảnh báo đỏ khi `_expiryInvalid == true`.
  - Parse `RewardOffer.fromJson` an toàn (kiểm tra null/empty cho `voucherCode`, `rewardId`, `value` hoặc trả `null` trong `RateResultModel.fromJson` nếu payload `rewardAward` không hợp lệ).

---

### BUG-SCRUM259-06: Endpoint công khai `GET /api/v1/surveys/session/{sessionId}` lộ thông tin nội bộ không qua xác thực và repo thiếu script DDL/RLS cho bảng `public.vouchers`

- **Mức độ nghiêm trọng:** Medium (Security / Access Control)
- **Ưu tiên:** P2
- **Trạng thái:** `CONFIRMED`
- **Test Case liên quan:** `SRC-259-12`
- **Vị trí mã nguồn:**
  - `backend/src/main/java/com/cxshield/backend/config/SecurityConfig.java` (dòng 35: `.requestMatchers("/api/v1/surveys/**", ...).permitAll()`)
  - `backend/src/main/java/com/cxshield/backend/controller/SurveyController.java` (dòng 84–88)
  - `database/n6_e6_1_reward_issuance.sql` & thư mục `database/`
- **Mô tả chi tiết:**
  1. **Lộ dữ liệu nội bộ qua endpoint không xác thực:** `GET /api/v1/surveys/session/{sessionId}` nằm dưới `/api/v1/surveys/**` (`permitAll()`) và trả trực tiếp entity `SurveySession` gồm `client_ip`, `user_agent`, `customer_id`, `business_id`, `branch_id` cho bất kỳ caller ẩn danh nào có UUID session.
  2. **Thiếu migration DDL & chính sách RLS cho `public.vouchers` trong Git:** Rà soát toàn bộ `database/*.sql` không tìm thấy câu lệnh `ALTER TABLE public.vouchers ENABLE ROW LEVEL SECURITY` hay `CREATE POLICY` cho bảng `vouchers` (khác với `alert_channels`, `feedbacks`, `invoices`, `brand_settings` đều đã có RLS tường minh trong repo). Do đó không thể kiểm chứng từ mã nguồn rằng `anon` hoặc nhân viên cơ sở khác bị chặn truy vấn trực tiếp bảng `public.vouchers` qua PostgREST.
  3. **Thiếu `branch_id` phát hành trên `public.vouchers`:** Câu lệnh `INSERT INTO public.vouchers` chỉ lưu `reward_id` (gắn với `business_id`), không lưu `branch_id` nơi khách quét QR khảo sát, hạn chế khả năng phân quyền kiểm soát/đối soát voucher theo chi nhánh cho `BRANCH_MANAGER`.
- **Bằng chứng automation:**
  - `VoucherE62SecurityTest.publicSessionEndpointExposesInternalSessionFieldsWithoutAuthentication` (MockMvc xác nhận HTTP 200 không JWT, trả đủ `client_ip`, `user_agent`, `customer_id`, `business_id`, `branch_id`).
  - `VoucherE62SourceTest.testDatabaseMigrationsMissingExplicitVouchersRlsAndBranchId`.
- **Kết quả mong đợi:**
  - Bỏ trả trực tiếp entity `SurveySession` ở endpoint công khai (dùng DTO chỉ trả trường cần thiết hoặc yêu cầu xác thực JWT + kiểm tra quyền sở hữu cơ sở/chi nhánh).
  - Bổ sung migration SQL bật RLS tường minh và policy theo `business_id` / vai trò cho `public.vouchers` (và cân nhắc lưu `issued_branch_id` nếu yêu cầu đối soát theo chi nhánh).
