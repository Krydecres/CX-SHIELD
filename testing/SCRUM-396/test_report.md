# Test Report — SCRUM-396: [E3.2] Kiểm thử chức năng so sánh hiệu quả giữa các chi nhánh

## 1. Mục tiêu và phạm vi

Kiểm thử chức năng hộp đen thủ công (`qa-bb`) trên ứng dụng chạy thật (Backend `:8080` + Flutter Web `:3000` + Supabase thật) cho Story **SCRUM-130** `[E3.2] So sánh Hiệu quả Phễu giữa các Chi nhánh (Multi-branch)` — màn **D5-02**, task code **SCRUM-287** (Phạm Hữu Đức, PR #111 commit `651396b`), trên mã nguồn `dev` @ `4b01930`.

- Bảng test case chi tiết: `testing/SCRUM-396/test_cases.md`

## 2. Môi trường kiểm thử

| Thành phần | Cấu hình |
| :-- | :-- |
| Mã nguồn | `dev` @ `4b01930` (nhánh `test/SCRUM-395-397-e3-2-branch-comparison`) |
| Backend | OpenJDK 21, Spring Boot 4.0.0, `http://localhost:8080`, `backend/.env` nối Supabase nhóm |
| Frontend | Flutter Web, `http://localhost:3000`, `--dart-define-from-file=config/app.json` |
| CSDL | Supabase PostgreSQL nhóm (`rpfuwnwanlbovozkykee`) |
| Dữ liệu thử | Cơ sở thử `"QA E32 1812"` (`CN01`, `CN02`, `CN03`) + 4 tài khoản thử `qa.cx.{owner,bm,cs,outsider}.e32.1812@example.test`. Toàn bộ dữ liệu thử đã được xóa khỏi Supabase sau khi kiểm thử hoàn tất. |
| Trình duyệt | Chromium Desktop (`1440×900`) và giả lập di động (`375×812`) |

## 3. Bảng tổng hợp kết quả

| Tổng TC | PASS | FAIL | BLOCKED | NOT RUN | Số Bug |
| :-: | :-: | :-: | :-: | :-: | :-: |
| 10 | 10 | 0 | 0 | 0 | 0 |

## 4. Kết quả theo nhóm chức năng

- **Hiển thị tổng hợp & đối chiếu CSDL (`TC-01`, `TC-02`):** 5 thẻ KPI, banner chi nhánh dẫn đầu (`Quận 3 · 100%`) và dưới trung bình (`Quận 1 · 66,7%`), biểu đồ thanh và bảng so sánh khớp 100% với 5 bảng Supabase và khớp 100% số liệu `D5-01` khi lọc `CN01`.
- **Tương tác bộ lọc & sắp xếp (`TC-03`, `TC-04`, `TC-05`):** Đổi `7 ngày qua` / `30 ngày qua` / `90 ngày qua` gọi đúng API và cập nhật UI mượt; sắp xếp cột `Hài lòng` tăng/giảm đúng và luôn giữ `CN03 · Quận 7` (`—`) ở cuối bảng.
- **Giao diện di động (`TC-06`):** Khung `375×812` hiển thị gọn, 0 lỗi tràn khung trên `D5-02`.
- **Phân quyền, biên & phục hồi lỗi mạng (`TC-07`, `TC-08`, `TC-09`, `TC-10`):** `BRANCH_MANAGER` chỉ thấy đúng `CN01` qua RLS; chưa đăng nhập chuyển về `#/login`; `OUTSIDER` nhận `404 BUSINESS_NOT_FOUND`; khoảng ngày `> 1 năm` / ngược / sai ISO trả `400`; mất kết nối máy chủ hiện banner lỗi + nút **Tải lại** phục hồi thành công khi kết nối trở lại.

## 5. Danh sách bug

Không phát hiện bug thuộc phạm vi Story **E3.2**.

*(Ghi chú quan sát ngoài phạm vi E3.2: trên màn `D5-01` `#/dashboard`, hàng bộ lọc đầu trang có cảnh báo `RenderFlex overflowed by 53 pixels on the right`; màn `D5-02` không bị.)*

## 6. Kết luận

**Đạt điều kiện kết thúc (Test Plan v2.2 mục 10.2)** — 10/10 test case thủ công trên ứng dụng & Supabase thật đều PASS kèm ảnh chụp màn hình và bằng chứng CSDL đầy đủ, 0 bug mở.
