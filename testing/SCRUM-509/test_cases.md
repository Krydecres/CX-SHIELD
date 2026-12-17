# Test Cases — SCRUM-509: [E33.1] Kiểm thử tự động trung tâm trợ giúp theo ngành

- **Story cha:** SCRUM-469 (`[E33.1] Trung tâm Trợ giúp & Kho Tri thức theo Ngành`)
- **Task code liên quan:** SCRUM-485 (Dev: Hiếu Vũ Đức)
- **Loại kiểm thử:** Automation & Regression (`qa-auto`)
- **Nhánh test:** `test/SCRUM-509-e33-1-help-center-auto` (tạo từ `origin/dev@69b1d9a`)
- **Tester:** Dong Gun Lê Ngô
- **Ngày lập:** 10/12/2026

| Mã TC | Lớp kiểm thử | Kịch bản tự động | Kết quả mong đợi | Kết quả thực tế | Trạng thái |
|---|---|---|---|---|---|
| TC-AUTO-509-01 | Backend MockMvc (`HelpCenterController`) | `POST /api/v1/help/articles` tạo bài viết theo ngành (`Nha khoa`, `F&B`), màn hình (`D3-05`, `D3-09`) kèm `videoUrl`, sau đó gọi `GET /api/v1/public/help/articles` với các bộ lọc | HTTP `200`, lọc đúng bài `published=true` theo `query`, `category`, `industry`, `screenCode`, giữ đủ `videoUrl`/`videoTitle` | Khớp hoàn toàn | PASS |
| TC-AUTO-509-02 | Backend MockMvc (`HelpCenterController`) | `GET /api/v1/public/help/articles/{slug}` (bài công bố vs bài nháp vs slug không tồn tại) và `GET /api/v1/public/help/categories` | Bài công bố trả `200`; bài nháp & slug lạ trả `404 ARTICLE_NOT_FOUND`; `categories` chỉ chứa danh mục bài công bố | Khớp hoàn toàn | PASS |
| TC-AUTO-509-03 | Backend MockMvc (`HelpCenterController`) | `PUT /api/v1/help/articles/{id}` cập nhật bài nháp thành công bố và xác minh xuất hiện ngay trên endpoint công khai | HTTP `200`, sau khi cập nhật `published=true` thì `GET /api/v1/public/help/articles/{slug}` trả `200` | Khớp hoàn toàn | PASS |
| TC-AUTO-509-04 | Frontend API Flow (`HelpCenterApi`) | Luồng đầy đủ: tìm kiếm theo ngành/màn hình/từ khóa -> lấy danh mục -> xem chi tiết theo slug -> tạo bài viết -> xử lý lỗi HTTP 404 | Mọi lời gọi dựng đúng URL/body, unwrap `ApiResponse.data`, và ném `ApiException` khi nhận 404 | Khớp hoàn toàn | PASS |
| TC-AUTO-509-05 | Full Regression Suite (Backend + Frontend) | Chạy toàn bộ bộ test hồi quy `mvnw test` (BE) và `flutter test` (FE) trên nhánh `test/SCRUM-509-e33-1-help-center-auto` | 100% test hồi quy BE và FE PASS, không phá vỡ chức năng hiện hữu | BE 749/749 PASS (`BUILD SUCCESS`), FE 400/400 PASS (`All tests passed!`) | PASS |
