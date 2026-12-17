# Test Report — SCRUM-347: [E30.1] Kiểm thử mã nguồn màn hướng dẫn đánh giá Google (M1-03)

## 1. Thông tin chung
- **Jira Task**: [SCRUM-347](https://nhom3qnu.atlassian.net/browse/SCRUM-347) (Story cha: [SCRUM-185](https://nhom3qnu.atlassian.net/browse/SCRUM-185))
- **Loại kiểm thử**: Kiểm thử mã nguồn (`qa-wb`)
- **Người thực hiện**: Dong Gun Lê Ngô
- **Thời gian**: 14/12/2026 (GMT+7)
- **Môi trường**: Nhánh `dev` (`fac0407`)
- **Test script**: `frontend/test/scrum_347_e30_1_google_guide_wb_test.dart` (7/7 widget test tự động PASS trên CI với viewport `600x1200`)

## 2. Tổng hợp kết quả
| Chỉ số | Giá trị |
| :--- | :--- |
| Tổng số Test Case | **8** |
| Pass | **6** |
| Fail | **2** (`TC-WB-347-05`, `TC-WB-347-08`) |
| Bug phát hiện | **2** ([SCRUM-610](https://nhom3qnu.atlassian.net/browse/SCRUM-610), [SCRUM-611](https://nhom3qnu.atlassian.net/browse/SCRUM-611)) |

## 3. Phân tích mã nguồn & Bug phát hiện
1. **[SCRUM-610](https://nhom3qnu.atlassian.net/browse/SCRUM-610)** *(High — Long Quốc Cường)*: `_showQuickGuide()` tại `frontend/lib/screens/m1_02_google_review_screen.dart:142-148` gọi `showModalBottomSheet` mặc định (`isScrollControlled: false`) và đặt `Column` không có `SingleChildScrollView` -> gây **RenderFlex overflow 113px–155px** trên mọi màn hình điện thoại (`360x640`, `430x932`, `800x600`), che mất bước 4 & 5.
2. **[SCRUM-611](https://nhom3qnu.atlassian.net/browse/SCRUM-611)** *(High — Long Quốc Cường)*: Khi cơ sở chưa cấu hình Google Place ID (`reviewDirectUrl == null`), `m1_02_google_review_screen.dart:105-107` vẫn hardcode fallback `placeid=ChIJ1234567890abcdef` thay vì báo lỗi/ẩn nút, đồng thời `POST /api/v1/surveys/google-redirect` bị `502` lỗi khóa ngoại `fk_survey_responses_review_platform_id`.
3. **Kiểm tra unit test của task code**: `frontend/test/scrum_165_166_167_155_156_185_test.dart` PASS trong bộ 442/442 Flutter tests; bộ Backend `mvn test` 877/877 PASS.

## 4. Kết luận
- Đã hoàn tất kiểm thử mã nguồn, bổ sung test script automation `scrum_347_e30_1_google_guide_wb_test.dart` (PASS 7/7) và tạo đủ 2 Bug Jira (`SCRUM-610`, `SCRUM-611`) cho dev khắc phục. Chuyển `SCRUM-347` -> **`In Review`**.
