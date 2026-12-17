# Test Report — SCRUM-507: [E33.1] Kiểm thử mã nguồn trung tâm trợ giúp theo ngành

- **Story cha:** SCRUM-469 (`[E33.1] Trung tâm Trợ giúp & Kho Tri thức theo Ngành`)
- **Task code liên quan:** SCRUM-485 (Dev: Hiếu Vũ Đức)
- **Loại kiểm thử:** White-box (`qa-wb`)
- **Nhánh test:** `test/SCRUM-507-e33-1-help-center` (tạo từ `origin/dev@69b1d9a`)
- **Tester:** Dong Gun Lê Ngô
- **Ngày thực hiện:** 10/12/2026

## 1. Tổng hợp kết quả
- **Tổng số test case:** 8
- **Pass:** 6
- **Fail:** 2 (`TC-WB-507-06`, `TC-WB-507-07`)
- **Blocked:** 0
- **Số Bug phát hiện:** 2 (`SCRUM-591`, `SCRUM-592`)

## 2. Kết quả chạy lệnh thực tế
1. **Backend JUnit (`Scrum507HelpCenterWhiteBoxTest` + `HelpCenterServiceTest`)**:
   - Lệnh: `.\mvnw.cmd test "-Dtest=Scrum507HelpCenterWhiteBoxTest,HelpCenterServiceTest"`
   - Kết quả: **12/12 PASS (`BUILD SUCCESS`)** (`HelpCenterServiceTest` 5/5, `Scrum507HelpCenterWhiteBoxTest` 7/7 — trong đó `tc06` & `tc07` chứng minh tái hiện lỗi).
   - Log: `testing/SCRUM-507/evidence/maven_test_507.log`
2. **Frontend Flutter Unit Test (`scrum_507_help_center_wb_test.dart`)**:
   - Lệnh: `flutter test test/features/e33_1_help_center/scrum_507_help_center_wb_test.dart`
   - Kết quả: **2/2 PASS**.
   - Log: `testing/SCRUM-507/evidence/flutter_test_507.log`
3. **Static Analysis (`flutter analyze`)**:
   - Lệnh: `flutter analyze lib/features/e33_1_help_center test/features/e33_1_help_center/scrum_507_help_center_wb_test.dart`
   - Kết quả: **No issues found!**.
   - Log: `testing/SCRUM-507/evidence/flutter_analyze_507.log`

## 3. Danh sách Bug phát hiện
| Mã Bug | Mức độ | Tóm tắt | Trạng thái |
|---|---|---|---|
| [SCRUM-591](https://nhom3qnu.atlassian.net/browse/SCRUM-591) | High | `[E33.1][HelpCenterController]` Thiếu kiểm tra quyền `PLATFORM_ADMIN` trên `GET/POST/PUT /api/v1/help/articles` | To Do (gán Hiếu Vũ Đức) |
| [SCRUM-592](https://nhom3qnu.atlassian.net/browse/SCRUM-592) | Medium | `[E33.1][HelpCenterService]` Không kiểm tra định dạng `videoUrl` khi tạo/cập nhật bài viết (chấp nhận `javascript:`) | To Do (gán Hiếu Vũ Đức) |

## 4. Kết luận
- Chức năng tìm kiếm, lọc theo ngành/màn hình/danh mục, tạo slug tiếng Việt và ẩn bài nháp khỏi endpoint công khai hoạt động tốt.
- Bắt buộc sửa lỗi phân quyền mức High (`SCRUM-591`) và lỗi validate `videoUrl` (`SCRUM-592`) trước khi đóng Story `SCRUM-469`.
