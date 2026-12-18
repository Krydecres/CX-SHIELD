# Test Report — SCRUM-395: [E3.2] Kiểm thử mã nguồn so sánh hiệu quả giữa các chi nhánh

## 1. Mục tiêu và phạm vi

Kiểm thử mã nguồn (hộp trắng, `qa-wb`) cho Story **SCRUM-130** `[E3.2] So sánh Hiệu quả Phễu giữa các Chi nhánh (Multi-branch)` — màn hình **D5-02**, task code **SCRUM-287** (Phạm Hữu Đức, PR #111 commit `651396b`), trên mã nguồn `dev` @ `4b01930`.

- Bảng test case chi tiết: `testing/SCRUM-395/test_cases.md`
- Postman collection: `testing/SCRUM-395/postman/SCRUM-395_E3.2_BranchComparison.postman_collection.json`

## 2. Môi trường kiểm thử

| Thành phần | Cấu hình |
| :-- | :-- |
| Mã nguồn | `dev` @ `4b01930` (nhánh kiểm thử `test/SCRUM-395-397-e3-2-branch-comparison`) |
| Backend | OpenJDK 21 / Spring Boot 4.0.0, cổng 8080, nối Supabase nhóm (`rpfuwnwanlbovozkykee`) |
| Frontend | Flutter stable (`flutter test`, `flutter analyze`) |
| Dữ liệu thử | Cơ sở thử `"QA E32 1812"` (`CN01`, `CN02`, `CN03`) + 4 tài khoản thử `qa.cx.{owner,bm,cs,outsider}.e32.1812@example.test` (đã dọn sạch sau kiểm thử) |
| Công cụ | JUnit 5 (`./mvnw test`), `flutter test`, `flutter analyze`, Postman collection + API probe trực tiếp trên Supabase thật |

## 3. Bảng tổng hợp kết quả

| Tổng TC | PASS | FAIL | BLOCKED | NOT RUN | Số Bug |
| :-: | :-: | :-: | :-: | :-: | :-: |
| 7 | 7 | 0 | 0 | 0 | 0 |

## 4. Kết quả theo nhóm kiểm tra

- **Unit test có sẵn:** Backend **9/9 PASS** (`BranchComparisonControllerTest`: 2, `BranchComparisonServiceTest`: 7); Frontend **4/4 PASS** (`d5_02_branch_comparison_page_test.dart`).
- **Phân quyền & RLS (kiểm chứng trên Supabase thật):**
  - Chưa đăng nhập / JWT giả → `401`.
  - Người ngoài cơ sở (`OUTSIDER`) → `404 BUSINESS_NOT_FOUND`.
  - `OWNER` thấy đủ 3 chi nhánh (`CN02` #1 100%, `CN01` #2 66,7%, `CN03` #3 trống).
  - `BRANCH_MANAGER` (chỉ gán `CN01`) chỉ nhận đúng `CN01`; `CASHIER` (chỉ gán `CN02`) chỉ nhận đúng `CN02` — RLS cô lập hoàn toàn.
- **Validation & xử lý lỗi:** Biên `366 ngày` hợp lệ (`200`), `367 ngày` trả `400 INVALID_DATE_RANGE`, `from > to` trả `400 INVALID_DATE_RANGE`, sai định dạng ISO trả `400 BAD_REQUEST` với thông báo tiếng Việt thống nhất.
- **Đối chiếu nghiệp vụ D5-01 vs D5-02:** Số liệu `CN01` khớp 100% (`scanCount=4, ratedCount=3, satisfiedCount=2, satisfactionRate=66.7`).
- **Bảo mật & quy ước mã:** 0 phát hiện lộ khóa bí mật hoặc hardcode màu; `flutter analyze` 0 issues.
- **Nhận xét review code (ghi chú nhẹ, không phải bug):** Trên `branch_comparison_page.dart`, các cột tỷ lệ/thời gian (`null`) luôn giữ ở cuối mọi chiều sắp xếp, còn cột số đếm (`Lượt quét`, `Khiếu nại`) dùng kiểu `int` (`0`) nên khi sắp xếp tăng dần chi nhánh `0` đứng đầu (phù hợp ý nghĩa số đếm).

## 5. Danh sách bug

Không phát hiện bug.

## 6. Kết luận

**Đạt điều kiện kết thúc (Test Plan v2.2 mục 10.2)** — 7/7 test case PASS kèm đầy đủ bằng chứng unit test, static analysis và API probe trên Supabase thật, 0 bug mở.
