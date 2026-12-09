# Test Report — SCRUM-310: [E6.1] Kiểm thử chức năng cấu hình quà tri ân

- **Mã task Jira:** `SCRUM-310` (`qa-bb`, `Sau-MVP`, Story point: `2`)
- **Story cha:** `SCRUM-137` (`[E6.1] Cấu hình Quà Tri Ân: voucher hoặc Quà Hiện vật / Giảm Bill Tức thì`)
- **Task code kiểm thử:** `SCRUM-257` (đã gộp vào nhánh `origin/dev@70bcfeb`)
- **Nhánh kiểm thử:** `test/SCRUM-310-e6-1-rewards-func`
- **Người thực hiện:** Dong Gun Lê Ngô
- **Ngày lập báo cáo:** `09/12/2026`
- **Quy chuẩn áp dụng:** Test Plan CX-SHIELD v2.0 (07/12/2026) — Mục 5.3, 6, 7.1, 7.2, 7.3, 9, 11.2

---

## 1. Mục tiêu và phạm vi kiểm thử

Thực hiện kiểm thử chức năng hộp đen (`qa-bb`) trực tiếp trên ứng dụng đang chạy cho **E6.1 — Cấu hình quà tri ân (D3-12) và luồng cấp quà tự động sau khảo sát (M1-01 / M1-02 / M1-04)**:
- Luồng khách hàng quét mã QR thật (`http://localhost:3000/?qr=MC-B04`) đánh giá thấp (2 sao) và đánh giá cao (5 sao) để kiểm chứng việc cấp quà tự động không phụ thuộc số sao.
- Luồng quản trị D3-12 (`http://localhost:3000/#/promotions`) với các nhóm test case bắt buộc: luồng chính, bỏ trống trường bắt buộc, dữ liệu sai định dạng, giá trị biên và phân quyền vai trò không có quyền.

---

## 2. Môi trường thực thi thực tế

| Thành phần | Cấu hình thực tế |
| :--- | :--- |
| **Hệ điều hành** | Windows 11 |
| **Backend** | Spring Boot 4.0.0 chạy thật tại `http://localhost:8080` (`.\mvnw.cmd spring-boot:run "-Dmaven.test.skip=true"` — buộc bỏ qua `test-compile` do lỗi biên dịch `SCRUM-546` đang tồn tại trên `origin/dev@70bcfeb`) |
| **Frontend** | Flutter Web chạy thật tại `http://localhost:3000` (`flutter run -d web-server --web-port 3000 --dart-define-from-file=config/app.json`) |
| **CSDL / Auth** | Supabase thật của nhóm (`https://rpfuwnwanlbovozkykee.supabase.co`) |
| **Trình duyệt** | Google Chrome (thao tác trực tiếp trên UI và ghi nhận log HTTP thực tế) |
| **Lưu ý môi trường** | 1) File `backend/.env` cục bộ chưa có `SUPABASE_SERVICE_ROLE_KEY`.<br>2) Supabase Auth bật yêu cầu xác nhận email khi đăng ký tài khoản mới và nhóm chưa cung cấp sẵn tài khoản test đã xác thực vai trò `OWNER`/`MANAGER`/`CASHIER`. |

---

## 3. Bảng tổng hợp kết quả kiểm thử

| Chỉ số | Số lượng | Tỷ lệ |
| :--- | :---: | :---: |
| **Tổng số Test Case** | **10** | **100%** |
| **PASS** | **0** | **0.0%** |
| **FAIL** | **2** (`TC-04`, `TC-05`) | **20.0%** |
| **BLOCKED** | **8** (`TC-01..03`, `TC-06..10`) | **80.0%** |
| **NOT RUN** | **0** | **0.0%** |
| **Tổng số Bug phát hiện mới** | **1** (`SCRUM-567`) | — |

---

## 4. Chi tiết lỗi phát hiện và vấn đề chặn kiểm thử

### 4.1. Bug mới phát hiện (đã tạo trên Jira)

| Mã Bug Jira | Mức độ (Priority) | Trạng thái | Tóm tắt lỗi | TC liên quan | Bằng chứng |
| :--- | :---: | :---: | :--- | :---: | :--- |
| **`SCRUM-567`** | Critical (`Highest`) | `To Do` *(Assignee: Long Quốc Cường)* | `[E6.1][M1-01/M1-02/M1-04] Khách quét QR khảo sát bị 401 UNAUTHORIZED khi gọi /api/v1/surveys/qr và /api/v1/surveys/rate nên không cấp được quà tri ân` | `TC-04`, `TC-05` | `evidence/TC-04_FAIL_feedback_400.png`, `evidence/TC-05_FAIL_5star_no_reward.png`, `evidence/TC-04_TC-05_api_logs.txt` |

**Phân tích thực tế khi chạy `TC-04` và `TC-05`:**
- Mở `http://localhost:3000/?qr=MC-B04` ở trạng thái khách chưa đăng nhập:
  - `GET http://localhost:8080/api/v1/surveys/qr/MC-B04` → **`401 UNAUTHORIZED`** (`"Phiên đăng nhập đã hết hạn, vui lòng đăng nhập lại."`).
  - `POST http://localhost:8080/api/v1/surveys/rate` → **`401 UNAUTHORIZED`**.
- **TC-04 (2 sao):** Khi khách nhập góp ý trên `M1-04` và bấm `Gửi Góp Ý Riêng Tới Quản Lý`, `POST http://localhost:8080/api/v1/feedbacks` trả **`400 BAD_REQUEST`** (`"Yêu cầu không hợp lệ."`), hiển thị thanh lỗi đỏ và không cấp được quà/voucher.
- **TC-05 (5 sao):** Màn hình `M1-02` mở ra nhưng **không hiển thị bất kỳ quà/voucher nào được cấp**.

### 4.2. Nguyên nhân `BLOCKED` của 8 Test Case quản trị (`TC-01..03`, `TC-06..10`)

- Giao diện đăng nhập `http://localhost:3000/#/login` hoạt động bình thường (`evidence/TC-01_BLOCKED_login_page.png`).
- Khi thử đăng ký tài khoản QA mới trực tiếp trên UI, Supabase Auth trả `200 OK` kèm trạng thái chờ xác thực email (`"Đã gửi email xác nhận tới ..."` — `evidence/TC-01_BLOCKED_signup_requires_email_confirm.png`).
- Do chưa có tài khoản `OWNER`/`MANAGER` và `CASHIER`/`STAFF` đã xác thực trên Supabase của nhóm, 8 test case trên màn quản trị D3-12 được ghi nhận trung thực là **`BLOCKED`** theo đúng quy chuẩn Test Plan v2.0 (không dùng mock hay unit test để thay thế `qa-bb`).

---

## 5. Kết luận & Đề xuất hành động tiếp theo

- **Kết luận:** **CHƯA ĐẠT (BLOCKED / FAIL)** — Không thể đóng Story `SCRUM-137` cho tới khi:
  1. Dev khắc phục lỗi **`SCRUM-567`** (và cấu hình/hướng dẫn đầy đủ `SUPABASE_SERVICE_ROLE_KEY` cho môi trường test thực tế để luồng khách quét QR cấp quà không trả `401`).
  2. Dev khắc phục lỗi biên dịch `SCRUM-546` trên `dev` để `.\mvnw.cmd spring-boot:run` chạy được mà không cần `-Dmaven.test.skip=true`.
  3. Nhóm cung cấp bộ tài khoản test đã xác thực email (1 `OWNER`/`MANAGER` và 1 `CASHIER`/`STAFF`) để Tester chạy lại toàn bộ `TC-01..TC-10` và đối chiếu trực tiếp trên Supabase Table Editor (`public.rewards`, `public.vouchers`).
