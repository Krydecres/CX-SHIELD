# Test Cases — SCRUM-507: [E33.1] Kiểm thử mã nguồn trung tâm trợ giúp theo ngành

- **Story cha:** SCRUM-469 (`[E33.1] Trung tâm Trợ giúp & Kho Tri thức theo Ngành`)
- **Task code liên quan:** SCRUM-485 (Dev: Hiếu Vũ Đức)
- **Loại kiểm thử:** White-box (`qa-wb`)
- **Nhánh test:** `test/SCRUM-507-e33-1-help-center` (tạo từ `origin/dev@69b1d9a`)
- **Tester:** Dong Gun Lê Ngô
- **Ngày lập:** 10/12/2026

| Mã TC | Phạm vi / Hàm kiểm thử | Tiền điều kiện | Dữ liệu đầu vào | Kết quả mong đợi | Kết quả thực tế | Trạng thái | Bug |
|---|---|---|---|---|---|---|---|
| TC-WB-507-01 | `HelpCenterService.search` | Có 3 bài (2 published, 1 draft) thuộc các ngành/màn hình khác nhau | Lọc kết hợp `query`, `category`, `industry`, `screenCode` (không phân biệt hoa/thường) | Chỉ trả bài `published=true` khớp đủ điều kiện, sắp xếp giảm dần theo `updatedAt` | Khớp hoàn toàn | PASS | — |
| TC-WB-507-02 | `HelpCenterService.getArticle` | Có 1 bài công bố và 1 bài nháp | Gọi với slug bài công bố, slug bài nháp, slug không tồn tại | Trả bài công bố; ném 404 `ARTICLE_NOT_FOUND` cho bài nháp và slug lạ | Khớp hoàn toàn | PASS | — |
| TC-WB-507-03 | `HelpCenterService.create` & `slugify` | Kho rỗng | Tiêu đề tiếng Việt có dấu `"Đặt QR tại bàn #1"`, tiêu đề rỗng `"   "`, tiêu đề trùng | Tạo slug `"dat-qr-tai-ban-1"`; từ chối tiêu đề trống (`TITLE_REQUIRED`) và trùng slug (`SLUG_EXISTS`); danh mục mặc định `"Chung"` | Khớp hoàn toàn | PASS | — |
| TC-WB-507-04 | `HelpCenterService.update` | Có 1 bài viết đã tạo | Cập nhật tiêu đề, nội dung, `published`, `videoUrl`; thử `id` không tồn tại và tiêu đề trống | Cập nhật thành công, giữ nguyên `slug` & `createdAt`; ném 404 với `id` lạ, 400 `TITLE_REQUIRED` với tiêu đề trống | Khớp hoàn toàn | PASS | — |
| TC-WB-507-05 | `HelpCenterService.listCategories` | Có bài published cùng/khác danh mục và bài draft danh mục riêng | Gọi `listCategories()` | Chỉ trả danh mục duy nhất của bài `published=true`, sắp xếp tăng dần, không chứa danh mục của bài nháp | Khớp hoàn toàn | PASS | — |
| TC-WB-507-06 | `HelpCenterController` (`GET/POST/PUT /api/v1/help/articles`) phân quyền `PLATFORM_ADMIN` | User đăng nhập vai trò thường (`STAFF`/`OWNER`), không phải `PLATFORM_ADMIN` | Gọi `GET /api/v1/help/articles`, `POST /api/v1/help/articles`, `PUT /api/v1/help/articles/{id}` | Phải từ chối bằng HTTP `403 Forbidden` vì chỉ `PLATFORM_ADMIN` được quản trị bài viết toàn nền tảng | `HelpCenterController` hoàn toàn không kiểm tra quyền `PLATFORM_ADMIN` (thậm chí không nhận `@AuthenticationPrincipal Jwt`), cho phép mọi user đã đăng nhập tạo/sửa bài viết và đọc bản nháp | FAIL | SCRUM-591 |
| TC-WB-507-07 | `HelpCenterService.create/update` validate `videoUrl` | Kho rỗng | Truyền `videoUrl = "javascript:alert(1)"` | Phải từ chối bằng HTTP `400 Bad Request` (chỉ chấp nhận `https://` hoặc `http://`) | Lưu trực tiếp `javascript:alert(1)` vào `help_articles` không có bước validate scheme | FAIL | SCRUM-592 |
| TC-WB-507-08 | Frontend `HelpArticle`, `HelpCenterApi` & `flutter analyze` | `frontend/lib/features/e33_1_help_center` | Parse JSON đủ/thiếu trường, gọi `search/categories/detail/create` qua `MockClient`, chạy `flutter analyze` | Parse đúng `bodyMarkdown`, `screenCode`, `videoUrl`, unwrap `data`; `flutter analyze` 0 lỗi | Khớp hoàn toàn (`No issues found!`) | PASS | — |
