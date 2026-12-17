# Test Report — SCRUM-508: [E33.1] Kiểm thử chức năng trung tâm trợ giúp theo ngành (D6-04)

## 1. Thông tin chung
- **Jira Task**: [SCRUM-508](https://nhom3qnu.atlassian.net/browse/SCRUM-508) (Story cha: [SCRUM-469](https://nhom3qnu.atlassian.net/browse/SCRUM-469))
- **Loại kiểm thử**: Kiểm thử chức năng thủ công trên ứng dụng chạy thật (`qa-bb`)
- **Người thực hiện**: Dong Gun Lê Ngô
- **Thời gian**: 12/12/2026 13:39–13:43 (GMT+7)
- **Môi trường**: Nhánh `dev` (`b913764`), Spring Boot `http://localhost:8080` + Flutter Web `http://localhost:3000` + Supabase Postgres thật (`rpfuwnwanlbovozkykee`)

## 2. Tổng hợp kết quả
| Chỉ số | Giá trị |
| :--- | :--- |
| Tổng số Test Case | **4** |
| Pass | **4** |
| Fail | **0** |
| Blocked | **0** |
| Tỷ lệ Pass | **100%** |
| Bug phát hiện | **0** |

## 3. Nhận xét & Đối chiếu dữ liệu thật
- Màn `Trung tâm Trợ giúp (D6-04)` tải danh sách bài viết + danh mục từ bảng thật `public.help_articles`, hỗ trợ tìm kiếm theo từ khóa (`QR`), lọc theo danh mục, ngành, mã màn hình (`D3-03`..`D6-01`) và xử lý gọn trường hợp không tìm thấy kết quả.
- *Lưu ý dữ liệu seed nhỏ (không phải lỗi code)*: trong bảng `public.help_articles` trên Supabase hiện có 1 bản ghi trùng tiêu đề `"Xử lý đánh giá 1-3 sao tại quán"` (`slug = 'xu ly-danh-gia-xau-ca-phe'` có dấu cách bên cạnh `'xu-ly-danh-gia-xau-ca-phe'`); có thể dọn 1 dòng dữ liệu seed này sau.

## 4. Danh mục bằng chứng (`testing/SCRUM-508/evidence/`)
- `tc01_help_center_loaded.png` — Màn D6-04 tải đầy đủ bài viết và bộ lọc.
- `tc02_help_search_qr.png` — Tìm kiếm từ khóa `QR` trả về đúng 3 bài viết.
- `tc03_help_search_empty.png` — Từ khóa không khớp hiển thị `"Không tìm thấy bài viết phù hợp."`.
- `tc04_help_article_detail.png` — Lọc kết hợp chip màn hình `D3-05`.
- `db_supabase_help_articles_508.png` — Đối chiếu trực tiếp bảng `public.help_articles` trên Supabase Postgres thật.

## 5. Kết luận
- **ĐẠT (PASS 4/4)** — Chuyển trạng thái Jira `SCRUM-508` sang **`In Review`**.
