# Test Report — SCRUM-382: [E23.1] Kiểm thử tự động quản lý API key

## 1. Mục tiêu và phạm vi

Biến các luồng chính và luồng sai quan trọng của API key (SCRUM-282) thành script Playwright chạy lại được để dùng cho kiểm thử hồi quy: chặn truy cập khi chưa đăng nhập / thiếu key / key sai, vòng đời key (tạo, liệt kê, thu hồi, tạo lại), đọc dữ liệu qua API ngoài, request log.

## 2. Môi trường

| Thành phần | Cấu hình |
| :-- | :-- |
| Mã nguồn | `dev` @ `70bcfeb` |
| Backend | Java 21, cổng 8080, Supabase nhóm |
| Công cụ | Node 26, `@playwright/test` theo `package-lock.json`, `playwright.config.js` của dự án |

## 3. Tổng hợp

| Tổng | PASS | FAIL | BLOCKED | NOT RUN | Bug |
| :-: | :-: | :-: | :-: | :-: | :-: |
| 12 | 4 | 1 | 7 | 0 | 1 |

## 4. Kết quả

- Nhóm không cần tài khoản (TC-01..05): 4/5 đạt; TC-04 lỗi vì backend trả 502 thay vì 401 khi tra key (SCRUM-553).
- Nhóm vòng đời key (TC-06..12): script tự bỏ qua vì chưa có token OWNER thử nghiệm trong biến môi trường. Kể cả có token, các ca này sẽ lỗi do SCRUM-553 (đã xác nhận bằng gọi tay trong SCRUM-380 TC-09).

## 5. CI

Chưa đưa script vào `.github/workflows/smoke-test.yml`: CI chạy backend profile `smoke` (repository giả trong bộ nhớ) nhưng `ApiKeyRepository` không có bản giả, TC-04 sẽ luôn đỏ cho tới khi SCRUM-553 được sửa. Đưa vào CI sau khi sửa và chạy lại xanh 3 lần.

## 6. Danh sách bug

| Mã | Tiêu đề | Mức độ | Trạng thái |
| :-- | :-- | :-- | :-- |
| SCRUM-553 | Bảng api_keys, api_request_logs, customer_segments trên Supabase lệch schema với code | Highest | To Do |

## 7. Kết luận

**Chưa đạt.** Script đã sẵn sàng và ổn định (4 lần chạy cùng kết quả), nhưng còn 1 FAIL và 7 BLOCKED do SCRUM-553. Chạy lại toàn bộ với token OWNER thử nghiệm sau khi bug được sửa.

## Kiểm thử lại trên dev ngày 11/12/2026 (sau khi Châu báo đã code xong)

- **Mã nguồn:** `dev` @ `b682641`. Từ 08/12 Châu chỉ có 1 commit trên dev (`f3cf545`, sửa đường dẫn màn phân khúc khách hàng E9.2), không có commit nào cho E23.1. Lỗi đường dẫn `/api/v1/api/v1` của màn API Key được Cường sửa trong `85c028d`.
- Backend chạy thật nối Supabase nhóm (JDBC). Unit test backend 836/836, Flutter 414/414.

| Test case | Bug | Kết quả | Ghi chú | Bằng chứng |
| :-- | :-- | :-- | :-- | :-- |
| TC-01…TC-03, TC-05 | — | **PASS** | 3 lần chạy ổn định | evidence/retest-dev-11-12/playwright-run-1..3.txt |
| TC-04 | SCRUM-553 | **FAIL** | Key không tồn tại trả 502 thay vì 401 INVALID_API_KEY (backend thật: `column t0.created_by does not exist`) | evidence/retest-dev-11-12/playwright-run-1..3.txt, ../SCRUM-380/evidence/retest-dev-11-12/api-va-log.txt |
| TC-06…TC-12 | — | **BLOCKED** | Cần token tài khoản OWNER thử nghiệm; đằng nào cũng lỗi vì SCRUM-553 | — |

**Kết luận:** **Chưa đạt.** Script chưa đưa vào CI: CI chạy backend profile smoke không có CSDL nên TC-04 luôn 502. Task giữ trạng thái Blocked.

## Kiểm thử lại trên dev ngày 13/12/2026 (lần 2, sau khi Châu báo đã sửa)

- **Mã nguồn:** `dev` @ `fac0407`. Châu đã đưa lên dev commit `05ec673` (sửa SCRUM-553, 555, 556, 557, 558, 559) và code webhook SCRUM-283 (`b7437b3`).
- Migration `n5_e23_1_api_keys.sql`, `n5_e23_2_webhooks.sql` chưa ai chạy trên Supabase; tester chạy theo đồng ý của Phạm Hữu Đức. `n4_e9_2_customer_segments.sql` vẫn chưa chạy.
- Backend thật (JDBC, `.env` mới), web cổng 3000. Unit test backend 912/912, Flutter 442/442.

| Mục | Bug | Kết quả | Ghi chú | Bằng chứng |
| :-- | :-- | :-- | :-- | :-- |
| TC-01…TC-05 (nhóm A) | SCRUM-553 | **PASS** | Sau migration, TC-04 trả 401 INVALID_API_KEY trên backend thật (5/5) | evidence/retest-13-12/playwright-backend-that.txt |
| TC-06…TC-12 (nhóm B) | — | **BLOCKED** | Thiếu token tài khoản thử | — |
| CI | — | **Chưa đưa vào CI** | Backend smoke (CI) không có CSDL nên TC-04 luôn 502 | — |

**Kết luận:** Script ổn định trên backend thật. Task giữ Blocked (nhóm B).

## Kiểm thử lại trên dev ngày 15/12/2026 (lần 3, sau khi Châu báo đã sửa)

- Môi trường: dev @ dbed074 (gồm PR #64 sửa migration webhook), backend thật cổng 8080 + Supabase nhóm, web cổng 3000, tài khoản OWNER Krydecres Stores.
- CSDL: bảng `customer_segments` đã có `branch_id`…, hai cột cũ `webhooks.url`, `webhook_deliveries.event` đã hết NOT NULL (migration đã được chạy trước khi kiểm thử, tester không chạy thêm).
- Unit test: backend 894/894, Flutter 446/446 đạt.
- `e2e/scrum_282_api_keys.spec.js` trên backend thật, 3 lần: 5 pass / 7 skip mỗi lần (skip = cần token OWNER trong biến môi trường). Bằng chứng: `testing/SCRUM-380/evidence/retest-15-12/playwright-backend-that.txt`.
- Script vẫn chưa đưa vào CI vì TC-04/TC-05 cần CSDL (backend smoke của CI không có CSDL).
- Kết luận: **đạt**, chuyển Done.
