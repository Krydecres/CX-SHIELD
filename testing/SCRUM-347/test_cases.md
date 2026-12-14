# Test Cases — SCRUM-347: [E30.1] Kiểm thử mã nguồn màn hướng dẫn đánh giá Google (M1-03)

- **Story cha**: SCRUM-185 (`[E30.1] Màn hình Chỉ dẫn Nhanh Thao tác Đánh giá Google`)
- **Task code liên quan**: SCRUM-271 (Long Quốc Cường — đã gộp code vào `dev@fac0407`)
- **Người thực hiện**: Dong Gun Lê Ngô (`qa-wb`)
- **Môi trường**: Nhánh `dev` (`fac0407`), Flutter SDK test (`flutter test`), phân tích tĩnh mã nguồn `frontend/lib/screens/m1_02_google_review_screen.dart` và migration `database/migrations/n6_e30_1_google_review_guide.sql`
- **Test script**: `frontend/test/scrum_347_e30_1_google_guide_wb_test.dart`

| Mã TC | Phân loại | Mô tả & Điều kiện kiểm thử | Kết quả mong đợi | Kết quả thực tế | Trạng thái |
| :--- | :--- | :--- | :--- | :--- | :--- |
| TC-WB-347-01 | Hiển thị M1-03 | Mở màn M1-02, bấm nút `Chỉ dẫn nhanh thao tác đánh giá` (`Key('google-review-guide-button')`) | Bottom sheet hiển thị đầy đủ tiêu đề, 5 bước đánh số 1–5 và lưu ý chính sách Google | Hiển thị đầy đủ trên viewport cao (`600x1200`) -> PASS logic nội dung *(nhưng tràn layout trên màn nhỏ — xem TC-WB-347-08 / Bug `SCRUM-610`)* | **PASS** |
| TC-WB-347-02 | Không ghi CSDL & giữ state | Mở và đóng bottom sheet M1-03, đếm số request HTTP gửi đi và kiểm tra từ khóa đã chọn | 0 request HTTP được gửi đi khi mở/đóng hướng dẫn; từ khóa đã chọn giữ nguyên | `apiCalls == 0`, từ khóa giữ nguyên không mất | **PASS** |
| TC-WB-347-03 | Điều hướng quay lại | Bấm nút Back trên AppBar của M1-02 | Pop về màn hình trước trong Navigator stack (hoặc thay thế bằng `M101RatingScreen` nếu không `canPop`) | Pop đúng về màn trước, không màn hình trắng | **PASS** |
| TC-WB-347-04 | Tương tác từ khóa & Clipboard | Bỏ chọn 1 từ khóa và bấm nút sao chép | Câu gợi ý cập nhật theo từ khóa đang chọn và ghi đúng vào Clipboard | Clipboard chứa đúng tên cơ sở và từ khóa còn chọn | **PASS** |
| TC-WB-347-05 | Xử lý lỗi thiếu link Google | Truyền `reviewDirectUrl = null` và mock API `recordGoogleRedirect` trả chuỗi rỗng | Không mở URL giả; hiển thị thông báo cơ sở chưa cấu hình link Google hoặc ẩn nút | **FAIL**: `m1_02_google_review_screen.dart:105-107` hardcode fallback `'https://search.google.com/local/writereview?placeid=ChIJ1234567890abcdef'` -> **Bug `SCRUM-611`** | **FAIL** |
| TC-WB-347-06 | Xử lý lỗi mạng API redirect | Mock `recordGoogleRedirect` ném Exception lỗi mạng | Không crash app, vẫn sao chép câu gợi ý và thông báo rõ | Không crash, clipboard vẫn ghi câu gợi ý thành công | **PASS** |
| TC-WB-347-07 | Giá trị biên từ khóa rỗng | Truyền `suggestedKeywords = []` | Tự dùng bộ 4 từ khóa mặc định và mở được M1-03 bình thường | Dùng đúng bộ mặc định `'Cà phê đậm đà ngon'...` | **PASS** |
| TC-WB-347-08 | Layout responsive màn điện thoại | Mở bottom sheet M1-03 trên màn hình `360x640`, `430x932` hoặc `800x600` | Bottom sheet hiển thị gọn, cuộn được, không RenderFlex overflow | **FAIL**: Tràn `113px` ở `430x932`, `139px` ở `800x600`, `155px` ở `360x640` tại `m1_02_google_review_screen.dart:148:18` do thiếu `isScrollControlled: true` và `SingleChildScrollView` -> **Bug `SCRUM-610`** | **FAIL** |
