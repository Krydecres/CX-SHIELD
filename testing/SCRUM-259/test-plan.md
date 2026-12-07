# Test Plan — SCRUM-259: [E6.2] Kiểm thử mã nguồn màn nhận và lưu voucher

- **Mã công việc (Jira):** `SCRUM-259`
- **Story cha:** `SCRUM-138` (`[E6.2] Màn hình Nhận & Lưu voucher`)
- **Task code đối ứng:** `SCRUM-258` (`feat: add M2-02 voucher screen and countdown flow`, commit `7230ef5`)
- **Sprint:** Sprint 2 – Tuần 1
- **Người lập & thực hiện:** Dong Gun Lê Ngô (QA White-box)
- **Nhánh gốc kiểm thử:** `origin/dev` (commit `41c0795`)
- **Nhánh làm việc QA:** `test/SCRUM-259-e6-2-voucher`
- **Ngày lập:** `07/12/2026`

---

## 1. Mục tiêu kiểm thử (Objectives)

Xác minh toàn diện chất lượng mã nguồn (White-box QA) cho tính năng nhận, hiển thị và lưu voucher sau khảo sát (**M2-02 / E6.2**):
1. Đảm bảo logic hiển thị mã voucher, mã QR, đồng hồ đếm ngược, sao chép/lưu voucher và điều hướng từ các màn khảo sát (`M1-02`, `M1-04`, `M1-06`) hoạt động chính xác.
2. Kiểm tra dữ liệu ghi vào bảng `public.vouchers` (đầy đủ cột, định dạng mã, chống cấp trùng/idempotency, giới hạn số lượng và thời hạn).
3. Kiểm tra phân quyền truy cập theo cơ sở (`business_id`) và chi nhánh (`branch_id`), xác thực JWT và chính sách RLS.
4. Kiểm tra xử lý dữ liệu đầu vào biên (mã rỗng, hết hạn, sai định dạng ngày, JSON thiếu trường/null) và khả năng chịu lỗi khi dịch vụ cấp quà gặp sự cố.
5. Đánh giá tình trạng biên dịch, thực thi và độ bao phủ của bộ unit test sẵn có từ task code.

---

## 2. Phạm vi kiểm thử (Scope)

### 2.1. Trong phạm vi (In-Scope)
- **Frontend (Flutter):** `M202VoucherScreen`, `RewardOfferCard`, `RewardOffer`, `RateResultModel`, `SurveyApiService`, `router.dart`, điểm tích hợp tại `M102GoogleReviewScreen`, `M104FeedbackScreen`, `M106ThankYouScreen`.
- **Backend (Spring Boot):** `SurveyRewardIssuer`, `SurveyRewardRepository`, `RewardAwardDto`, `SurveyServiceImpl`, `SurveyController`, `RewardController`, `VoucherRedemptionController`, `SecurityConfig`.
- **Database / SQL:** `database/n6_e6_1_reward_issuance.sql`, `database/n6_e6_3_voucher_redemptions.sql` và rà soát migration RLS liên quan bảng `public.vouchers`.
- **Unit Tests hiện có:** `m2_02_voucher_screen_test.dart`, `m1_04_feedback_screen_test.dart`, `SurveyRewardIssuerTest.java`, `SurveyControllerTest.java`.

### 2.2. Ngoài phạm vi (Out-of-Scope)
- Kiểm thử quét QR vật lý bằng camera trên thiết bị di động ở màn hình thu ngân `M2-08` (thuộc phạm vi E6.3 / `SCRUM-260`).
- Kiểm thử hiệu năng tải đồng thời (load/stress test) và chính sách RLS thiết lập thủ công trực tiếp trên Supabase Dashboard ngoài mã nguồn Git.

---

## 3. Chiến lược & Kỹ thuật kiểm thử (Test Strategy)

| Cấp độ / Loại kiểm thử | Công cụ / Framework | Trọng tâm áp dụng |
| :--- | :--- | :--- |
| **Static Code & SQL Review** | Rà soát mã nguồn Dart, Java, PL/pgSQL | Luồng dữ liệu `vouchers`, nhánh `IF FOUND` idempotency, quyền `GRANT/REVOKE`, RLS, xử lý ngoại lệ |
| **Backend Unit White-box** | JUnit 5 + Mockito (`VoucherE62SourceTest.java`) | Logic sinh mã/UUID ổn định, retry `23505`, null-safety `toDto`, ngoại lệ `submitRating`, kiểm tra cấu trúc SQL |
| **Backend Security & Access Control** | Spring Boot Test + MockMvc + JWT (`VoucherE62SecurityTest.java`) | Chặn 401 khi không có JWT trên API quản lý quà/đổi quà, phát hiện lỗ hổng lộ dữ liệu trên endpoint công khai |
| **Frontend Widget & Unit White-box** | Flutter Test + MockClient (`scrum_259_voucher_source_test.dart`) | Render QR/4 loại quà, đếm ngược & vòng đời `Timer`, Clipboard, điều hướng M1-02/04/06 → M2-02, trạng thái biên & JSON malformed |
| **Regression Testing** | Maven Wrapper (`.\mvnw.cmd test`) + `flutter test` | Chạy hồi quy toàn dự án sau khi bổ sung bộ test mới để đảm bảo không ảnh hưởng module khác |

---

## 4. Môi trường & Dữ liệu kiểm thử (Environment & Test Data)

- **Hệ điều hành:** Windows 11 (PowerShell 5.1)
- **Backend Runtime:** Java 21 target (JDK 25), Spring Boot 4.0.0, Maven Wrapper
- **Frontend Runtime:** Flutter SDK (`flutter test`, `flutter analyze`)
- **Dữ liệu kiểm thử:** 100% fixture/mock cục bộ (`Mockito`, `MockClient`, `Clock` giả lập) — không sử dụng tài khoản, secret hay dữ liệu production.

---

## 5. Tiêu chí Vào / Ra (Entry & Exit Criteria)

- **Entry Criteria (Điều kiện bắt đầu):**
  - Task code `SCRUM-258` đã được đẩy lên nhánh `origin/dev` và chuyển sang trạng thái `In Review`.
  - Mã nguồn đầy đủ của Frontend, Backend và SQL migration liên quan đã có mặt trên `origin/dev`.
- **Exit Criteria (Điều kiện hoàn thành kiểm thử):**
  - 100% test cases thiết kế (`20/20`) được thực thi đầy đủ (0 `NOT RUN`, 0 `BLOCKED`).
  - Toàn bộ automation test scripts mới chạy sạch (`BUILD SUCCESS`, `All tests passed!`, `flutter analyze` 0 lỗi).
  - Mọi bug phát hiện được ghi nhận đầy đủ bằng chứng (file, số dòng, bước tái hiện, log) trong `bug-reports.md` và sẵn sàng tạo bug trên Jira.
  - Đủ bộ 5 tài liệu (`test-plan.md`, `test-cases.md`, `test-scripts.md`, `test-report.md`, `bug-reports.md`) được đẩy lên nhánh `test/SCRUM-259-e6-2-voucher` và comment kết quả trên Jira `SCRUM-259`.
- **Điều kiện nghiệm thu (Pass Criteria cho Story E6.2):** Không còn bug mức độ `Critical` hoặc `High` chưa được sửa và kiểm thử lại (Retest).

---

## 6. Rủi ro & Biện pháp ứng phó (Risks & Mitigation)

| Rủi ro | Mức độ | Biện pháp xử lý |
| :--- | :---: | :--- |
| Lỗi biên dịch unit test sẵn có trên `origin/dev` chặn chạy toàn bộ Maven test | Cao | Ghi nhận rõ thành `BUG-SCRUM259-01` kèm log gốc; chỉ sửa tối thiểu literal trong file test trên nhánh QA để chạy trọn bộ automation mà tuyệt đối không chạm mã nguồn production |
| Chính sách RLS bảng `vouchers` không có file migration trong Git | Trung bình | Báo cáo rõ giới hạn trong `test-report.md` và mở `BUG-SCRUM259-06` yêu cầu Dev đồng bộ DDL/RLS vào `database/` |
| Chạy kiểm thử dùng dữ liệu giả làm sai lệch với thực tế | Thấp | Xác minh trực tiếp trên mã nguồn thật, không làm đẹp số liệu Pass/Fail (tuân thủ tiêu chí Trung thực) |

---

## 7. Danh mục sản phẩm bàn giao (Deliverables)

1. **Test Plan:** [test-plan.md](test-plan.md)
2. **Test Cases:** [test-cases.md](test-cases.md)
3. **Test Scripts (Automation):** [test-scripts.md](test-scripts.md) + `VoucherE62SourceTest.java` + `VoucherE62SecurityTest.java` + `scrum_259_voucher_source_test.dart`
4. **Test Report:** [test-report.md](test-report.md)
5. **Bug Reports:** [bug-reports.md](bug-reports.md)
