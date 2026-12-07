# Bug Reports — SCRUM-259 (Theo mẫu chuẩn Jira — Test Plan v2.0 Mục 9)

- **Project Jira:** `Nhom3QNU (SCRUM)` | **Work type:** `Bug`
- **Labels:** `Sau-MVP` | **Sprint:** `SCRUM Sprint 2`
- **Assignee gợi ý:** Người code `SCRUM-258` (`cuongpipe`)
- **Link work item:** `relates to SCRUM-138`, `relates to SCRUM-259` *(riêng BUG-SCRUM259-01 chọn thêm `blocks SCRUM-259` vì chặn biên dịch test backend trên `dev`)*

---

## 1. BUG-SCRUM259-01 — Priority Jira: `Highest` (Critical)

- **Summary:** `[E6.2][SurveyRewardIssuer] Lỗi biên dịch SurveyRewardIssuerTest trên dev và NullPointerException trong toDto() khi value null`
- **Description (Copy thẳng vào Jira):**
```text
Môi trường: dev @ 41c0795, Java 21 (JDK 25), Maven Wrapper, Windows 11
Tài khoản / vai trò: N/A (Kiểm thử mã nguồn qa-wb)
Test case phát hiện: TC-01, TC-04 trong testing/SCRUM-259/test_cases.md

Các bước tái hiện:
1. Checkout nhánh origin/dev tại commit 41c0795 (chứa commit 064d9a8 "fix lỗi rate").
2. Chạy lệnh: cd backend; .\mvnw.cmd test "-Dtest=SurveyRewardIssuerTest"
3. Quan sát thêm hàm SurveyRewardIssuer.toDto() (dòng 63-66) khi RPC trả SurveyRewardResult(issued=true, value=null).

Kết quả mong đợi:
- Toàn bộ unit test backend biên dịch và PASS (BUILD SUCCESS).
- SurveyRewardIssuer.toDto() xử lý an toàn khi SurveyRewardResult.value là null, không ném NullPointerException.

Kết quả thực tế:
1. Maven testCompile báo BUILD FAILURE:
   SurveyRewardIssuerTest.java:[34,113] incompatible types: int cannot be converted to java.lang.Long
   SurveyRewardIssuerTest.java:[52,97] incompatible types: int cannot be converted to java.lang.Long
2. SurveyRewardIssuer.toDto() thực hiện auto-unbox Long null -> primitive long gây NullPointerException (đã xác minh bằng VoucherE62SourceTest.testNullValueWhenIssuedTrueThrowsNullPointerException).

Tần suất: luôn xảy ra (5/5 lần)
Bằng chứng: testing/SCRUM-259/evidence/TC-01_FAIL.txt, testing/SCRUM-259/evidence/TC-04_FAIL.txt
Ghi chú: Commit 064d9a8 đổi SurveyRewardResult.value từ long -> Long nhưng chưa sửa SurveyRewardIssuerTest.java (1 -> 1L, 0 -> 0L) và chưa kiểm tra null ở SurveyRewardIssuer.toDto().
```

---

## 2. BUG-SCRUM259-02 — Priority Jira: `High`

- **Summary:** `[E6.2][SurveyServiceImpl] Lỗi phát hành voucher làm sập toàn bộ API POST /api/v1/surveys/rate dù đã lưu đánh giá`
- **Description (Copy thẳng vào Jira):**
```text
Môi trường: dev @ 41c0795, Java 21, Spring Boot 4.0.0, Windows 11
Tài khoản / vai trò: Khách hàng quét QR (public)
Test case phát hiện: TC-05 trong testing/SCRUM-259/test_cases.md

Các bước tái hiện:
1. Mở backend/src/main/java/com/cxshield/backend/service/impl/SurveyServiceImpl.java (dòng 182-230).
2. Giả lập SurveyRewardRepository.issue() ném SupabaseException(500, "42883", "function public.issue_survey_reward does not exist") (tương đương chạy VoucherE62SourceTest.testSubmitRatingFailsEntireRequestWhenRewardIssuanceThrows).
3. Gọi POST /api/v1/surveys/rate với sessionId hợp lệ và starRating = 5.

Kết quả mong đợi:
Lỗi cấp quà phụ trợ được bọc try/catch, ghi log cảnh báo và API vẫn trả HTTP 200 kèm kết quả phân luồng đánh giá (rewardAward = null).

Kết quả thực tế:
Toàn bộ submitRating() ném SupabaseException (HTTP 502 UPSTREAM_ERROR) dù survey_sessions đã cập nhật COMPLETED và survey_responses đã lưu vào CSDL; phía Flutter rơi vào local fallback (local-...) mất kết quả thật.

Tần suất: luôn xảy ra (5/5 lần khi RPC issue_survey_reward lỗi)
Bằng chứng: testing/SCRUM-259/evidence/TC-05_FAIL.txt
Ghi chú: SurveyServiceImpl.java dòng 228-230 chưa bọc try/catch quanh surveyRewardIssuer.award(session).
```

---

## 3. BUG-SCRUM259-03 — Priority Jira: `High`

- **Summary:** `[E6.2][SQL/vouchers] Nhánh idempotency issue_survey_reward trả sai expiresAt và bỏ qua trạng thái USED/EXPIRED`
- **Description (Copy thẳng vào Jira):**
```text
Môi trường: dev @ 41c0795, Supabase PostgreSQL migration database/n6_e6_1_reward_issuance.sql
Tài khoản / vai trò: service_role (RPC public.issue_survey_reward)
Test case phát hiện: TC-13 trong testing/SCRUM-259/test_cases.md

Các bước tái hiện:
1. Mở database/n6_e6_1_reward_issuance.sql dòng 68-84.
2. Quan sát truy vấn nhánh kiểm tra voucher đã tồn tại cho p_voucher_id:
   SELECT code INTO v_existing_code FROM public.vouchers WHERE id = p_voucher_id;
3. Chạy kiểm chứng VoucherE62SourceTest.testSqlIdempotencyBranchReturnsRewardExpiryInsteadOfVoucherExpiryAndIgnoresStatus.

Kết quả mong đợi:
Nhánh IF FOUND đọc đúng v.expires_at và v.status từ bản ghi trong public.vouchers; trả đúng hạn dùng đã cấp của voucher và không trả issued=true như voucher mới nếu voucher đã USED hoặc EXPIRED.

Kết quả thực tế:
Chỉ lấy cột code; trường expiresAt trả về v_expires_at của bảng public.rewards hiện tại (sẽ lệch nếu chủ cơ sở đổi cấu hình hạn quà) và hoàn toàn bỏ qua v.status của voucher.

Tần suất: luôn xảy ra (5/5 lần)
Bằng chứng: testing/SCRUM-259/evidence/TC-13_FAIL.txt
Ghi chú: Cần sửa câu truy vấn thành SELECT code, expires_at, status INTO v_existing_code, v_existing_expires_at, v_existing_status FROM public.vouchers WHERE id = p_voucher_id;
```

---

## 4. BUG-SCRUM259-04 — Priority Jira: `High`

- **Summary:** `[E6.2][M2-02] Thiếu chức năng lưu ảnh/lưu voucher và mất trắng voucher khi tải lại trang`
- **Description (Copy thẳng vào Jira):**
```text
Môi trường: dev @ 41c0795, Flutter Web, Chrome, Windows 11
Tài khoản / vai trò: Khách hàng quét QR (chưa đăng nhập)
Test case phát hiện: TC-11 trong testing/SCRUM-259/test_cases.md

Các bước tái hiện:
1. Mở frontend/lib/screens/m2_02_voucher_screen.dart và frontend/lib/app/router.dart.
2. Hoàn tất khảo sát để mở màn hình M2-02 (Voucher của bạn).
3. Tìm thao tác Lưu/Tải ảnh voucher về thiết bị; hoặc thử tải lại trang (F5) / mở đường dẫn /voucher/... khi chưa đăng nhập.
4. Chạy kiểm chứng scrum_259_voucher_source_test.dart nhóm SRC-259-05.

Kết quả mong đợi:
Khách có thể lưu voucher (tải ảnh QR/thẻ voucher về máy hoặc lưu cục bộ) và mở lại voucher đã nhận mà không bị mất khi tải lại trang.

Kết quả thực tế:
- M202VoucherScreen chỉ có nút "Sao chép mã voucher" (copy chuỗi vào clipboard), không có nút lưu/tải ảnh QR hay lưu vào SharedPreferences.
- GoRouter không khai báo route công khai cho /voucher hoặc /m2-02 (sessionRedirect đẩy về /login); backend không có endpoint tra cứu lại voucher theo phiên -> tải lại trang mất hoàn toàn voucher.

Tần suất: luôn xảy ra (5/5 lần)
Bằng chứng: testing/SCRUM-259/evidence/TC-11_FAIL.txt
Ghi chú: Thiếu yêu cầu "Lưu voucher" trong Story cha SCRUM-138 ([E6.2] Màn hình Nhận & Lưu voucher).
```

---

## 5. BUG-SCRUM259-05 — Priority Jira: `Medium`

- **Summary:** `[E6.2][M2-02/RewardOffer] Thiếu xử lý biên mã rỗng/hết hạn/ngày sai và TypeError trong RewardOffer.fromJson`
- **Description (Copy thẳng vào Jira):**
```text
Môi trường: dev @ 41c0795, Flutter Web, Windows 11
Tài khoản / vai trò: Khách hàng quét QR
Test case phát hiện: TC-14 trong testing/SCRUM-259/test_cases.md

Các bước tái hiện:
1. Chạy flutter test test/scrum_259_voucher_source_test.dart (nhóm SRC-259-17 và SRC-259-18).
2. Kiểm tra M202VoucherScreen với voucherCode = "", expiresAt trong quá khứ, và expiresAt = "invalid-iso-date".
3. Kiểm tra RewardOffer.fromJson và SurveyApiService.submitRating khi JSON trả rewardAward có value = null hoặc thiếu voucherCode.

Kết quả mong đợi:
- Chặn vẽ QR/disable nút sao chép khi voucherCode rỗng hoặc voucher đã hết hạn.
- Hiển thị màu cảnh báo đỏ khi expiresAt sai định dạng.
- RewardOffer.fromJson kiểm tra null an toàn, không làm hỏng quá trình parse RateResultModel.

Kết quả thực tế:
- voucherCode rỗng vẫn vẽ QrImageView và cho sao chép chuỗi rỗng báo "Đã sao chép mã voucher.".
- Voucher đã hết hạn vẫn hiển thị QR rõ và bật nút sao chép.
- expiresAt sai định dạng dùng màu vàng nâu bình thường (0xFF92400E) thay vì đỏ lỗi (0xFFB91C1C).
- RewardOffer.fromJson ném TypeError -> SurveyApiService.submitRating nuốt lỗi và rớt sang local fallback (responseId = local-...), mất dữ liệu đánh giá thật và voucher.

Tần suất: luôn xảy ra (5/5 lần)
Bằng chứng: testing/SCRUM-259/evidence/TC-14_FAIL.txt
Ghi chú: File liên quan: frontend/lib/screens/m2_02_voucher_screen.dart (dòng 62-67, 108-157) và frontend/lib/core/models/reward_offer_model.dart (dòng 12-20).
```

---

## 6. BUG-SCRUM259-06 — Priority Jira: `Medium`

- **Summary:** `[E6.2][Security/DB] Endpoint GET /api/v1/surveys/session/{id} mở công khai lộ thông tin nội bộ và thiếu script RLS bảng vouchers`
- **Description (Copy thẳng vào Jira):**
```text
Môi trường: dev @ 41c0795, Spring Boot 4.0.0, database/*.sql
Tài khoản / vai trò: Người dùng ẩn danh (không JWT)
Test case phát hiện: TC-03 trong testing/SCRUM-259/test_cases.md

Các bước tái hiện:
1. Gửi GET /api/v1/surveys/session/{sessionId} không kèm Authorization header (hoặc chạy VoucherE62SecurityTest.publicSessionEndpointExposesInternalSessionFieldsWithoutAuthentication).
2. Rà soát toàn bộ tệp database/*.sql tìm DDL & ENABLE ROW LEVEL SECURITY / CREATE POLICY cho bảng public.vouchers và cột branch_id trong database/n6_e6_1_reward_issuance.sql.

Kết quả mong đợi:
- Không lộ thông tin nhạy cảm (client_ip, user_agent, customer_id) qua endpoint không xác thực.
- Thư mục database/ có migration bật RLS và policy phân quyền rõ ràng cho bảng public.vouchers.

Kết quả thực tế:
1. GET /api/v1/surveys/session/{sessionId} nằm dưới permitAll() và trả HTTP 200 OK kèm trực tiếp entity SurveySession chứa client_ip, user_agent, customer_id, business_id, branch_id.
2. Toàn bộ database/*.sql chưa có lệnh ALTER TABLE public.vouchers ENABLE ROW LEVEL SECURITY / CREATE POLICY; câu lệnh INSERT vào public.vouchers cũng không lưu branch_id phát hành.

Tần suất: luôn xảy ra (5/5 lần)
Bằng chứng: testing/SCRUM-259/evidence/TC-03_FAIL.txt
Ghi chú: File liên quan: SecurityConfig.java (dòng 35), SurveyController.java (dòng 84-88), database/n6_e6_1_reward_issuance.sql.
```
