# Test Report — SCRUM-510: [E33.2] Kiểm thử mã nguồn checklist thiết lập ban đầu

- **Story cha:** SCRUM-470 (`[E33.2] Checklist Thiết lập Ban đầu & Hướng dẫn Tương tác trong Ứng dụng`)
- **Task code liên quan:** SCRUM-486 (Dev: Hiếu Vũ Đức)
- **Loại kiểm thử:** White-box (`qa-wb`)
- **Nhánh test:** `test/SCRUM-510-e33-2-checklist` (tạo từ `origin/dev@69b1d9a`)
- **Tester:** Dong Gun Lê Ngô
- **Ngày thực hiện:** 10/12/2026

## 1. Tổng hợp kết quả
- **Tổng số test case:** 8
- **Pass:** 6
- **Fail:** 2 (`TC-WB-510-06`, `TC-WB-510-07`)
- **Blocked:** 0
- **Số Bug phát hiện:** 2 (`SCRUM-593`, `SCRUM-594`)

## 2. Kết quả chạy lệnh thực tế
1. **Backend JUnit (`Scrum510ChecklistWhiteBoxTest` + `OnboardingChecklistServiceTest`)**:
   - Lệnh: `.\mvnw.cmd test "-Dtest=Scrum510ChecklistWhiteBoxTest,OnboardingChecklistServiceTest"`
   - Kết quả: **9/9 PASS (`BUILD SUCCESS`)** (`OnboardingChecklistServiceTest` 2/2, `Scrum510ChecklistWhiteBoxTest` 7/7 — trong đó `tc06` & `tc07` chứng minh tái hiện lỗi).
   - Log: `testing/SCRUM-510/evidence/maven_test_510.log`
2. **Frontend Flutter Unit Test (`scrum_510_checklist_wb_test.dart`)**:
   - Lệnh: `flutter test test/features/e33_2_onboarding_checklist/scrum_510_checklist_wb_test.dart`
   - Kết quả: **2/2 PASS**.
   - Log: `testing/SCRUM-510/evidence/flutter_test_510.log`
3. **Static Analysis (`flutter analyze`)**:
   - Lệnh: `flutter analyze lib/features/e33_2_onboarding_checklist test/features/e33_2_onboarding_checklist/scrum_510_checklist_wb_test.dart`
   - Kết quả: **No issues found!**.
   - Log: `testing/SCRUM-510/evidence/flutter_analyze_510.log`

## 3. Danh sách Bug phát hiện
| Mã Bug | Mức độ | Tóm tắt | Trạng thái |
|---|---|---|---|
| [SCRUM-593](https://nhom3qnu.atlassian.net/browse/SCRUM-593) | Medium | `[E33.2][OnboardingChecklistService]` Cho phép bỏ qua (`skipped=true`) bước bắt buộc (`required=true`) và vẫn tính vào tiến độ hoàn thành | To Do (gán Hiếu Vũ Đức) |
| [SCRUM-594](https://nhom3qnu.atlassian.net/browse/SCRUM-594) | Medium | `[E33.2][OnboardingChecklistService]` Nhân viên vai trò `STAFF` có thể `reset`/thay đổi toàn bộ checklist thiết lập của cơ sở | To Do (gán Hiếu Vũ Đức) |

## 4. Kết luận
- Khởi tạo 9 bước mặc định, backfill `targetPath`/`targetLabel`, cách ly theo `businessId` và tính phần trăm tiến độ hoạt động ổn định.
- Cần sửa 2 lỗi phân quyền & nghiệp vụ (`SCRUM-593`, `SCRUM-594`) trước khi đóng Story `SCRUM-470`.
