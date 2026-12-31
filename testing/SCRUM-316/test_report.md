# Test Report — SCRUM-316: [E6.3] Kiểm thử tự động màn thu ngân đổi quà

- **Mã task Jira:** `SCRUM-316` (`qa-auto`, `Sau-MVP`)
- **Story cha:** `SCRUM-139` (`[E6.3] Màn hình Thu ngân Đổi quà (M2-08)`)
- **Task code kiểm thử:** `SCRUM-260` (`origin/dev@70bcfeb`)
- **Nhánh kiểm thử:** `test/SCRUM-316-e6-3-redemption-auto`
- **Người thực hiện:** Dong Gun Lê Ngô
- **Ngày lập báo cáo:** `09/12/2026`
- **Quy chuẩn áp dụng:** Test Plan CX-SHIELD v2.0 (07/12/2026)

---

## 1. Phạm vi kiểm thử tự động (`qa-auto`)

- Backend automation (`VoucherRedemptionE63AutomationTest.java`): smoke đổi mã thủ công `MANUAL_CODE` trong SLA < 3s, ghi nhận `POS` ("Đã gửi quà tại bàn"), quét `QR_SCAN`, và chống đổi trùng / hết hạn / không tồn tại (`409`/`404`).
- Frontend automation (`scrum_316_redemption_automation_test.dart`): thao tác E2E trên `M208CashierScreen` nhập mã thủ công, tích chọn quà tại bàn `POS`, và chuyển đổi chi nhánh khi cơ sở có nhiều chi nhánh.

---

## 2. Tổng hợp kết quả

| Chỉ số | Số lượng | Tỷ lệ |
| :--- | :---: | :---: |
| **Tổng số Test Case** | **8** | **100%** |
| **PASS** | **8** | **100%** |
| **FAIL** | **0** | **0%** |
| **BLOCKED** | **0** | **0%** |
| **Bug phát hiện mới** | **0** *(tái hiện lỗi biên dịch `SCRUM-546` có sẵn trên `dev`)* | — |

### Kết quả chạy lệnh thực tế
- Backend Automation (`VoucherRedemptionE63AutomationTest`): **3/3 PASS** (`BUILD SUCCESS`) — `evidence/TC-01_to_TC-03_backend_auto.txt`.
- Backend Regression (`mvnw test`): **610/610 PASS** (`BUILD SUCCESS`, 1m03s) — `evidence/TC-07_backend_regression.txt`.
- Frontend Automation (`scrum_316_redemption_automation_test.dart`): **3/3 PASS** (`All tests passed!`) — `evidence/TC-04_to_TC-06_frontend_auto.txt`.
- Frontend Regression (`flutter test`): **358/358 PASS** (`All tests passed!`, 1m15s) — `evidence/TC-08_frontend_regression.txt`.
