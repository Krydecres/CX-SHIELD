# Test Cases — SCRUM-349: [E30.1] Kiểm thử tự động màn hướng dẫn đánh giá Google (M1-03)

- **Story cha**: SCRUM-185 (`[E30.1] Màn hình Chỉ dẫn Nhanh Thao tác Đánh giá Google`)
- **Người thực hiện**: Dong Gun Lê Ngô (`qa-auto`)
- **Test script**: `frontend/test/scrum_349_e30_1_google_guide_auto_test.dart`
- **Không hardcode secrets**: Sử dụng `MockClient` + dữ liệu test mẫu cục bộ.

| Mã TC | Phân loại | Kịch bản tự động | Kết quả mong đợi | Kết quả thực tế | Trạng thái |
| :--- | :--- | :--- | :--- | :--- | :--- |
| AUTO-349-01 | Smoke luồng chính (5★) | Mở M1-02 (5 sao) -> bấm `Chỉ dẫn nhanh thao tác đánh giá` -> xác minh tiêu đề & bước 5 -> đóng bottom sheet -> bấm `Đăng Đánh Giá Lên Google Maps` | `POST /google-redirect` được gọi, Clipboard chứa câu gợi ý đúng tên cơ sở | PASS (`flutter test`) | **PASS** |
| AUTO-349-02 | Smoke luồng 4★ | Mở M1-02 (4 sao) -> xác minh lời cảm ơn 4 sao -> mở bottom sheet M1-03 | Hiển thị đúng lời cảm ơn 4 sao và mở được bảng chỉ dẫn nhanh | PASS (`flutter test`) | **PASS** |
| AUTO-349-03 | Hồi quy tích hợp (E6.2 + E25.1 + E30.1) | Mở M1-02 có kèm `RewardOffer` (thẻ quà tri ân M2-02) & nút `Giới thiệu bạn bè (M2-03)` -> mở M1-03 | Không xung đột widget/state giữa thẻ quà, nút giới thiệu và bottom sheet chỉ dẫn nhanh | PASS (`flutter test`) | **PASS** |
