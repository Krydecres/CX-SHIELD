# Test Cases — SCRUM-441 [E21.2] Kênh đánh giá đa nền tảng (D3-08, task code SCRUM-302)

## 1. Thông tin chung
- **Subtask QA:** `SCRUM-441` | **Story:** `SCRUM-172` | **Task code:** `SCRUM-302` (Dong Gun Lê Ngô)
- **Màn hình:** D3-08 — Kênh đánh giá đa nền tảng (`/#/funnel/review-platforms`)
- **Môi trường:** Backend `localhost:8080`, Flutter Web `localhost:3000` (headed mode, Chrome CDP port 9222), Supabase thật (`rpfuwnwanlbovozkykee`)
- **Tài khoản QA:** `longcuongctb@gmail.com` / `admin1` (vai trò OWNER, cơ sở "Chăn Thi", chi nhánh "CN01")
- **Người kiểm thử:** Cường (Long Quốc Cường) | **Ngày:** 19/12/2026

## 2. Danh sách test case

| ID | Tên Test Case | Kiểu | Tiền điều kiện | Dữ liệu nhập | Kết quả mong đợi |
|----|---------------|------|----------------|--------------|------------------|
| TC-01 | Đăng nhập và truy cập D3-08 | Manual (chrome-devtools) | Trang login hiển thị | Email: longcuongctb@gmail.com, Mật khẩu: admin1 | Đăng nhập thành công, chuyển hướng về dashboard, menu sidebar hiển thị "Kênh đánh giá" |
| TC-02 | Bật Accessibility / Semantics | Manual (chrome-devtools) | Đã đăng nhập, ở D3-08 | Bấm `<flt-semantics-placeholder>` "Enable accessibility" | Flutter semantics tree hiển thị (66+ flt-semantics nodes), các nút bấm có thể tương tác qua accessibility |
| TC-03 | Áp dụng mẫu 60/40 | Manual (chrome-devtools) | Đã bật Accessibility | Bấm nút "Mẫu 60/40" | Google Maps Phân bổ: 60%, TripAdvisor Phân bổ: 40%, Tổng tỷ lệ: 100% / 100% |
| TC-04 | Chia đều % | Manual (chrome-devtools) | Đã áp dụng mẫu 60/40 | Bấm nút "Chia đều %" | Google Maps Phân bổ: 50%, TripAdvisor Phân bổ: 50%, Tổng tỷ lệ: 100% / 100% |
| TC-05 | Nhập URL Google Maps và lưu cấu hình | Manual (chrome-devtools) | Đã chia đều % | Nhập URL: `https://maps.google.com/review/chanti` vào trường "Đường dẫn đánh giá trực tiếp (Google Maps)", bấm "Lưu cấu hình" | Thông báo lưu thành công, URL được lưu, dữ liệu giữ nguyên |
| TC-06 | Kiểm tra dữ liệu giữ nguyên sau reload | Manual (chrome-devtools) | Đã lưu cấu hình | Reload trang D3-08 | Google Maps URL giữ nguyên, tỷ lệ 50%/50%, tổng 100%/100% |
| TC-07 | Backend API PUT review-platforms | Automation (Playwright / curl) | Có token JWT | PUT `/api/v1/branches/{branchId}/review-platforms` với platforms có URL và weights | Trả 200 OK, lưu thành công |
| TC-08 | Backend API GET review-platforms | Automation (Playwright / curl) | Có token JWT | GET `/api/v1/branches/{branchId}/review-platforms` | Trả 200 OK, danh sách platforms đúng |
| TC-09 | Backend API GET distribution | Automation (Playwright / curl) | Có token JWT | GET `/api/v1/branches/{branchId}/review-platforms/distribution` | Trả 200 OK, thống kê phân bổ đúng |

## 3. Ghi hạn chế kỹ thuật
- **Flutter CanvasKit:** Các trường text input trong Flutter Web CanvasKit không hiển thị trên HTML DOM thông thường. Việc gõ văn bản qua HTML `<input>` manipulation hoặc `chrome-devtools_type_text` không đồng bộ với `TextEditingController` của Flutter. Do đó, TC-05 (nhập URL và lưu cấu hình qua UI Flutter) **không thể hoàn tất bằng chrome-devtools**. Cần nhập URL bằng tay trên thiết bị thật hoặc sử dụng Flutter driver/tester có khả năng tương tác trực tiếp với Flutter widget tree.
- **Back-end API:** TC-07, TC-08, TC-09 đã được verify 200 OK qua curl trực tiếp trước đó.
