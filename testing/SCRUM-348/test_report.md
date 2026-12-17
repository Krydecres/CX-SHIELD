# Test Report — SCRUM-348: [E30.1] Kiểm thử chức năng màn hướng dẫn đánh giá Google (M1-03)

## 1. Thông tin chung
- **Jira Task**: [SCRUM-348](https://nhom3qnu.atlassian.net/browse/SCRUM-348) (Story cha: [SCRUM-185](https://nhom3qnu.atlassian.net/browse/SCRUM-185))
- **Loại kiểm thử**: Kiểm thử chức năng thủ công trên ứng dụng chạy thật (`qa-bb`)
- **Người thực hiện**: Dong Gun Lê Ngô
- **Thời gian**: 14/12/2026 15:54–15:56 (GMT+7)
- **Môi trường**: Nhánh `dev` (`fac0407`), Spring Boot `http://localhost:8080` + Flutter Web `http://localhost:3000` + Supabase Postgres thật (`rpfuwnwanlbovozkykee`)

## 2. Tổng hợp kết quả
| Chỉ số | Giá trị |
| :--- | :--- |
| Tổng số Test Case | **5** |
| Pass | **3** |
| Fail | **2** (`TC-BB-348-03`, `TC-BB-348-04`) |
| Tỷ lệ Pass | **60%** |
| Bug phát hiện | **2** ([SCRUM-610](https://nhom3qnu.atlassian.net/browse/SCRUM-610), [SCRUM-611](https://nhom3qnu.atlassian.net/browse/SCRUM-611)) |

## 3. Lỗi phát hiện trên ứng dụng thật
1. **[SCRUM-610](https://nhom3qnu.atlassian.net/browse/SCRUM-610)** *(High — Long Quốc Cường)*: Mở bảng hướng dẫn M1-03 trên điện thoại nhỏ `360x640` bị **`BOTTOM OVERFLOWED BY 155 PIXELS`** (dải sọc vàng/đen đè lên bước 4 và che mất bước 5).
2. **[SCRUM-611](https://nhom3qnu.atlassian.net/browse/SCRUM-611)** *(High — Long Quốc Cường)*: Bấm `Đăng Đánh Giá Lên Google Maps` trên cơ sở chưa gắn Place ID làm `POST /api/v1/surveys/google-redirect` bị **`502 UPSTREAM_ERROR`** (vi phạm khóa ngoại `fk_survey_responses_review_platform_id`), còn UI vẫn mở link placeholder giả `ChIJ1234567890abcdef`.

## 4. Danh mục bằng chứng (`testing/SCRUM-348/evidence/`)
- `tc01_m1_02_with_guide_btn.png` — Màn M1-02 sau khi chấm 5 sao, hiển thị nút M1-03.
- `tc02_m1_03_guide_sheet.png` — Bảng hướng dẫn M1-03 trên viewport `430x860`.
- `tc03_google_redirect_clicked.png` — Thao tác chuyển sang Google Maps (`POST /google-redirect` 502).
- `tc04_4star_small_viewport_guide.png` — Lỗi `BOTTOM OVERFLOWED BY 155 PIXELS` trên màn hình `360x640`.
- `db_supabase_help_e30_1.png` — Đối chiếu bảng `public.help_articles` trên Supabase Postgres thật.

## 5. Kết luận
- Đã kiểm thử thật đầy đủ luồng M1-03, phát hiện và tạo 2 Bug High (`SCRUM-610`, `SCRUM-611`). Chuyển `SCRUM-348` -> **`In Review`**.
