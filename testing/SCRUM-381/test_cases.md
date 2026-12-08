# Test Cases — SCRUM-381: [E23.1] Kiểm thử chức năng quản lý API key

- **Story:** SCRUM-176 [E23.1] Quản lý Mã Truy cập API — màn D5-13 (`/#/api-keys`)
- **Task code:** SCRUM-282, commit `891d5ad`, đã merge vào `dev`
- **Loại kiểm thử:** Kiểm thử chức năng (qa-bb, hộp đen, thủ công trên ứng dụng đang chạy)
- **Phiên bản kiểm thử:** `dev` @ `70bcfeb`
- **Người thực hiện:** Phạm Hữu Đức
- **Ngày thực hiện:** 08/12/2026, 12:46–12:54 (GMT+7)

## 1. Điều kiện chuẩn bị

1. Backend `dev` cổng 8080 (`./mvnw spring-boot:run -Dmaven.test.skip=true` do SCRUM-560), Supabase nhóm.
2. Web `flutter run -d web-server --web-port 3000 --dart-define-from-file=config/app.json` (CORS backend chỉ cho phép cổng 3000).
3. Đăng nhập tài khoản OWNER cơ sở **Krydecres Stores**, chi nhánh **Krydecres Stores**.
4. Máy tính: 1366×850. Điện thoại: giả lập 375×812.

Ảnh chụp từ browser pane không có đồng hồ hệ thống; giờ chụp ghi ở cột Kết quả thực tế.

## 2. Danh sách test case

| ID | Nhóm | Tên test case | Điều kiện đầu vào | Các bước | Kết quả mong đợi | Kết quả thực tế | Trạng thái | Bằng chứng | Bug ID |
| :-- | :-- | :-- | :-- | :-- | :-- | :-- | :-- | :-- | :-- |
| TC-01 | Chức năng | Mở màn API Key xem danh sách key và request logs | Đã đăng nhập OWNER | 1. Bấm menu **API Key**<br>2. Quan sát danh sách | Hiện danh sách key của chi nhánh (hoặc trạng thái trống) và bảng request logs | (12:46) Hiện lỗi "Không thể tải dữ liệu API Key: Đã xảy ra lỗi máy chủ: No static resource api/v1/api/v1/businesses/…". Network: `GET /api/v1/api/v1/.../api-keys` → 500 | **FAIL** | `evidence/TC-01_FAIL.jpg` | SCRUM-554 |
| TC-02 | Luồng sai | Tạo key khi bỏ trống tên | Ở màn API Key | 1. Bấm **Tạo API Key**<br>2. Để trống tên, bấm **Tạo key** | Không gửi yêu cầu, giữ hộp thoại | (12:47) Hộp thoại giữ nguyên, không có request POST. Không có dòng chữ báo lỗi dưới ô nhập (góp ý nhỏ) | **PASS** | `evidence/TC-02_PASS_a.jpg`, `evidence/TC-02_PASS_b.jpg` | — |
| TC-03 | Chức năng | Tạo API key mới với tên hợp lệ | Ở màn API Key | 1. Bấm **Tạo API Key**<br>2. Nhập "QA SCRUM-381 TC-03"<br>3. Bấm **Tạo key** | Hiện plain key `cxs_live_…` một lần kèm nút sao chép; key mới vào danh sách trạng thái ACTIVE; bảng `api_keys` thêm 1 dòng | (12:48) Báo "Tạo API Key thất bại: … No static resource api/v1/api/v1/…". Network: `POST` → 500. Gọi đúng đường dẫn thì backend trả 502 (thiếu cột `created_by`) | **FAIL** | `evidence/TC-03_FAIL.jpg`, `../SCRUM-380/evidence/api-09_owner-correct-path.txt` | SCRUM-554, SCRUM-553 |
| TC-04 | Chức năng | Plain key chỉ hiện một lần | Có key vừa tạo ở TC-03 | 1. Đóng hộp thoại key<br>2. Tải lại trang | Danh sách chỉ hiện `keyPrefix`, không hiện lại plain key | Không chạy được vì TC-03 không tạo được key | **BLOCKED** | — | SCRUM-553, SCRUM-554 |
| TC-05 | Chuyển trạng thái | Thu hồi key | Có key ACTIVE | 1. Bấm **Thu hồi** ở key<br>2. Xác nhận | Key chuyển REVOKED, có `revoked_at`; gọi API ngoài bằng key đó bị 401 | Không chạy được vì chưa có key | **BLOCKED** | — | SCRUM-553, SCRUM-554 |
| TC-06 | Chuyển trạng thái | Tạo lại key | Có key ACTIVE hoặc REVOKED | 1. Bấm **Tạo lại**<br>2. Xác nhận | Key cũ REVOKED, key mới ACTIVE cùng tên, hiện plain key mới một lần | Không chạy được vì chưa có key | **BLOCKED** | — | SCRUM-553, SCRUM-554 |
| TC-07 | Chức năng | Request logs ghi lại lượt gọi API ngoài | Có key ACTIVE | 1. Gọi `GET /api/v1/external/reviews` bằng key<br>2. Tải lại màn API Key | Bảng logs có dòng mới: phương thức, endpoint, mã 200, thời gian | Không chạy được vì chưa có key và màn không tải được logs | **BLOCKED** | — | SCRUM-553, SCRUM-554 |
| TC-08 | Giao diện | Bố cục màn API Key trên máy tính | 1366×850 | 1. Mở `/#/api-keys` | Một thanh menu trái, một thanh tiêu đề như các màn khác | (12:46) Hiện **2 thanh menu trái** và **2 thanh tiêu đề** "API Key" lồng nhau | **FAIL** | `evidence/TC-08_FAIL.jpg` | SCRUM-555 |
| TC-09 | Luồng sai | Màn API Key trên điện thoại | Giả lập 375×812 | 1. Mở `/#/api-keys` | Một header, nội dung đọc được | (12:54) **2 header** "API Key" + chọn chi nhánh chồng nhau, chiếm gần 1/3 màn; thông báo lỗi dài tràn nhiều dòng | **FAIL** | `evidence/TC-09_FAIL.jpg` | SCRUM-555, SCRUM-554 |
| TC-10 | Phân quyền | Nhân viên / quản lý chi nhánh không quản lý được API key | Tài khoản BRANCH_MANAGER hoặc nhân viên | 1. Đăng nhập vai trò đó<br>2. Tìm menu API Key, mở `/#/api-keys` | Không thấy menu hoặc bị từ chối | Không chạy được: chưa có tài khoản nhân viên thử nghiệm | **BLOCKED** | — | — |

## 3. Tổng hợp

- **Tổng:** 10 (luồng sai: TC-02, TC-09, TC-10) — **PASS:** 1 — **FAIL:** 4 — **BLOCKED:** 5 — **NOT RUN:** 0
- **Bug:** SCRUM-553, SCRUM-554, SCRUM-555
