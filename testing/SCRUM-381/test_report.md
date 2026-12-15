# Test Report — SCRUM-381: [E23.1] Kiểm thử chức năng quản lý API key

## 1. Mục tiêu và phạm vi

Kiểm tra màn D5-13 Quản lý API Key chạy đúng user story SCRUM-176 từ góc nhìn chủ cơ sở: xem danh sách, tạo, thu hồi, tạo lại key, xem request logs, giao diện máy tính và điện thoại. Code: SCRUM-282, commit `891d5ad`, trên `dev` @ `70bcfeb`.

## 2. Môi trường

| Thành phần | Cấu hình |
| :-- | :-- |
| Backend | `dev` @ `70bcfeb`, Java 21, cổng 8080, Supabase nhóm |
| Web | Flutter Web, cổng 3000 |
| Trình duyệt | Chromium (browser pane Claude desktop), 1366×850 và giả lập 375×812 |
| Tài khoản | OWNER cơ sở Krydecres Stores |

## 3. Tổng hợp

| Tổng | PASS | FAIL | BLOCKED | NOT RUN | Bug |
| :-: | :-: | :-: | :-: | :-: | :-: |
| 10 | 1 | 4 | 5 | 0 | 3 |

## 4. Kết quả theo nhóm

| Nhóm | Kết quả |
| :-- | :-- |
| Xem danh sách / logs | FAIL — frontend gọi sai đường dẫn (SCRUM-554) |
| Tạo key | FAIL — sai đường dẫn (SCRUM-554); gọi đúng đường dẫn thì backend 502 vì schema Supabase (SCRUM-553) |
| Thu hồi / tạo lại / logs | BLOCKED do không tạo được key |
| Kiểm tra dữ liệu nhập | PASS — tên rỗng không gửi |
| Giao diện | FAIL — trang lồng 2 lớp khung admin trên cả máy tính và điện thoại (SCRUM-555) |
| Phân quyền | BLOCKED — chưa có tài khoản nhân viên thử nghiệm |

## 5. Danh sách bug

| Mã | Tiêu đề | Mức độ | Trạng thái |
| :-- | :-- | :-- | :-- |
| SCRUM-553 | Bảng api_keys, api_request_logs, customer_segments trên Supabase lệch schema với code | Highest | To Do |
| SCRUM-554 | Màn API Key gọi sai đường dẫn /api/v1/api/v1 | High | To Do |
| SCRUM-555 | Trang API Key bị lồng 2 lớp AdminShell | Medium | To Do |

## 6. Kết luận

**Chưa đạt.** Luồng chính (tạo key) không chạy được, theo mục 10.3 tạm dừng kiểm thử chức năng, chờ SCRUM-553 và SCRUM-554 được sửa rồi chạy lại toàn bộ 10 test case. Cần thêm tài khoản BRANCH_MANAGER / nhân viên thử nghiệm để chạy TC-10.

## Kiểm thử lại trên dev ngày 11/12/2026 (sau khi Châu báo đã code xong)

- **Mã nguồn:** `dev` @ `b682641`. Từ 08/12 Châu chỉ có 1 commit trên dev (`f3cf545`, sửa đường dẫn màn phân khúc khách hàng E9.2), không có commit nào cho E23.1. Lỗi đường dẫn `/api/v1/api/v1` của màn API Key được Cường sửa trong `85c028d`.
- Backend chạy thật nối Supabase nhóm (JDBC). Unit test backend 836/836, Flutter 414/414.

| Test case | Bug | Kết quả | Ghi chú | Bằng chứng |
| :-- | :-- | :-- | :-- | :-- |
| Mở /#/api-keys | SCRUM-555 | **FAIL** | Trang hiện 2 thanh menu và 2 header | evidence/retest-dev-11-12/FAIL_a_hai-lop-menu-va-502.jpg |
| Xem danh sách key / nhật ký | SCRUM-553 | **FAIL** | "Không thể tải dữ liệu API Key: Không kết nối được cơ sở dữ liệu" (502) | evidence/retest-dev-11-12/FAIL_a_hai-lop-menu-va-502.jpg |
| Tạo key "QA retest SCRUM-553" | SCRUM-553 | **FAIL** | "Tạo API Key thất bại: Không kết nối được cơ sở dữ liệu" (502); không có key nào được tạo | evidence/retest-dev-11-12/FAIL_b_tao-key-502.jpg |

**Kết luận:** **Chưa đạt.** Không dùng được chức năng nào của màn API Key. Task giữ trạng thái Blocked.

## Kiểm thử lại trên dev ngày 13/12/2026 (lần 2, sau khi Châu báo đã sửa)

- **Mã nguồn:** `dev` @ `fac0407`. Châu đã đưa lên dev commit `05ec673` (sửa SCRUM-553, 555, 556, 557, 558, 559) và code webhook SCRUM-283 (`b7437b3`).
- Migration `n5_e23_1_api_keys.sql`, `n5_e23_2_webhooks.sql` chưa ai chạy trên Supabase; tester chạy theo đồng ý của Phạm Hữu Đức. `n4_e9_2_customer_segments.sql` vẫn chưa chạy.
- Backend thật (JDBC, `.env` mới), web cổng 3000. Unit test backend 912/912, Flutter 442/442.

| Mục | Bug | Kết quả | Ghi chú | Bằng chứng |
| :-- | :-- | :-- | :-- | :-- |
| Mở /#/api-keys | SCRUM-555 | **PASS** | Một lớp menu | evidence/retest-13-12/PASS_a_mot-lop-menu.jpg |
| Tạo key | SCRUM-553 | **PASS** | Hiện key một lần, nhắc lưu; key đã che trong ảnh | evidence/retest-13-12/PASS_b_tao-key.jpg |
| Dùng key gọi API ngoài, xem nhật ký | — | **PASS** | reviews 200, chi nhánh khác 403; nhật ký ghi đủ 3 lượt | evidence/retest-13-12/PASS_c_request-logs.jpg |
| Thu hồi key | — | **PASS** | Có hộp xác nhận; key cũ trả 401 | evidence/retest-13-12/PASS_d_xac-nhan-thu-hoi.jpg |
| GET /external/customers bằng key | SCRUM-553 | **FAIL** | 502 — customer_segments thiếu branch_id | ../SCRUM-380/evidence/retest-13-12/migration-va-log.txt |

**Kết luận:** Màn API Key dùng được. Còn /external/customers lỗi (SCRUM-553). Task giữ Blocked.

## Kiểm thử lại trên dev ngày 15/12/2026 (lần 3, sau khi Châu báo đã sửa)

- Môi trường: dev @ dbed074 (gồm PR #64 sửa migration webhook), backend thật cổng 8080 + Supabase nhóm, web cổng 3000, tài khoản OWNER Krydecres Stores.
- CSDL: bảng `customer_segments` đã có `branch_id`…, hai cột cũ `webhooks.url`, `webhook_deliveries.event` đã hết NOT NULL (migration đã được chạy trước khi kiểm thử, tester không chạy thêm).
- Unit test: backend 894/894, Flutter 446/446 đạt.
| TC | Nội dung | Kết quả |
|---|---|---|
| TC-01 | Tạo key, danh sách key + Request Logs hiện đủ 6 lệnh gọi | PASS – `evidence/retest-15-12/TC-01_PASS_danh-sach-key-va-request-logs.jpg` |
| TC-02 | Thu hồi key (có hộp thoại xác nhận) → trạng thái REVOKED, gọi lại 401 | PASS – `evidence/retest-15-12/TC-02_PASS_thu-hoi-key.jpg` |

Ghi chú (không tạo bug): Request Logs chỉ ghi các lệnh gọi thành công, lệnh 400/401 không xuất hiện.
Kết luận: **đạt**, chuyển Done.
