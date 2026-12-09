# Test Report — SCRUM-314: [E6.3] Kiểm thử mã nguồn màn thu ngân đổi quà

- **Mã task Jira:** `SCRUM-314` (`qa-wb`, `Sau-MVP`)
- **Story cha:** `SCRUM-139` (`[E6.3] Màn hình Thu ngân Đổi quà (M2-08)`)
- **Task code kiểm thử:** `SCRUM-260` (`origin/dev@70bcfeb`)
- **Nhánh kiểm thử:** `test/SCRUM-314-e6-3-redemption`
- **Người thực hiện:** Dong Gun Lê Ngô
- **Ngày lập báo cáo:** `09/12/2026`
- **Quy chuẩn áp dụng:** Test Plan CX-SHIELD v2.0 (07/12/2026)

---

## 1. Phạm vi kiểm thử mã nguồn (`qa-wb`)

- **Backend:** `VoucherRedemptionController.java`, `VoucherRedemptionService.java`, `VoucherRedemptionServiceTest.java`.
- **Database / RLS:** `database/n6_e6_3_voucher_redemptions.sql` (`private.redeem_voucher_internal`, `public.redeem_voucher`, bảng `public.voucher_redemptions`).
- **Frontend:** `m2_08_cashier_screen.dart`, `voucher_redemption_api.dart`, `m2_08_cashier_screen_test.dart`, `voucher_redemption_api_test.dart`.

---

## 2. Tổng hợp kết quả

| Chỉ số | Số lượng | Tỷ lệ |
| :--- | :---: | :---: |
| **Tổng số Test Case** | **10** | **100%** |
| **PASS** | **9** | **90.0%** |
| **FAIL** | **1** (`TC-06`) | **10.0%** |
| **BLOCKED** | **0** | **0%** |
| **Bug phát hiện mới** | **1** (`SCRUM-568`) | — |

### Kết quả chạy lệnh thực tế
- Backend E6.3 (`VoucherRedemptionE63SourceTest` + `VoucherRedemptionServiceTest`): **11/11 PASS** (`BUILD SUCCESS`, 32.9s) — `evidence/TC-01_to_TC-07_backend_wb.txt`.
- Frontend E6.3 (`scrum_314_redemption_source_test.dart` + `m2_08_cashier_screen_test.dart` + `voucher_redemption_api_test.dart`): **7/7 PASS**, `flutter analyze`: **No issues found!** — `evidence/TC-08_to_TC-10_frontend_wb.txt`.

---

## 3. Bug phát hiện

| Mã Bug Jira | Priority | Trạng thái | Tóm tắt | TC |
| :--- | :---: | :---: | :--- | :---: |
| **`SCRUM-568`** | Medium | `To Do` | `[E6.3][VoucherRedemptionService] Thiếu kiểm tra null cho kết quả RPC redeem_voucher gây NullPointerException (HTTP 500)` | `TC-06` |

*(Ghi nhận thêm lỗi biên dịch `SCRUM-546` đã mở sẵn trên `dev` ở `SurveyRewardIssuerTest.java:34,52`, chỉ mở khóa 2 literal `1L`/`0L` trong file test để chạy Maven, không sửa mã nguồn production.)*
