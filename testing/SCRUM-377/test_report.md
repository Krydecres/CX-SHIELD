# Test Report — SCRUM-377: [E25.1] Kiểm thử mã nguồn link giới thiệu sau khảo sát

- **Mã task Jira:** `SCRUM-377` (`qa-wb`, `Sau-MVP`)
- **Story cha:** `SCRUM-180` (`[E25.1] Link giới thiệu sau khảo sát`)
- **Task code kiểm thử:** `SCRUM-281` (`origin/dev@70bcfeb`)
- **Nhánh kiểm thử:** `test/SCRUM-377-e25-1-referral`
- **Người thực hiện:** Dong Gun Lê Ngô
- **Ngày lập báo cáo:** `09/12/2026`
- **Quy chuẩn áp dụng:** Test Plan CX-SHIELD v2.0 (07/12/2026)

---

## 1. Tổng hợp kết quả

| Chỉ số | Số lượng | Tỷ lệ |
| :--- | :---: | :---: |
| **Tổng số Test Case** | **8** | **100%** |
| **PASS** | **7** | **87.5%** |
| **FAIL** | **1** (`TC-08`) | **12.5%** |
| **BLOCKED** | **0** | **0%** |
| **Bug phát hiện mới** | **1** (`SCRUM-575`) | — |

### Kết quả chạy lệnh thực tế
- Backend E25.1 (`ReferralE251SourceTest` + `ReferralServiceImplTest`): **9/9 PASS** (`BUILD SUCCESS`, 29.3s) — `evidence/TC-01_to_TC-05_backend_wb.txt`.
- Frontend E25.1 (`m2_03_referral_screen_test.dart`): **4/4 PASS**; `flutter analyze` báo **10 cảnh báo `avoid_relative_lib_imports`** trên file test `SCRUM-281` — `evidence/TC-06_to_TC-08_frontend_wb.txt`.

---

## 2. Bug đã tạo trên Jira

| Mã Bug Jira | Priority | Trạng thái | Tóm tắt | TC |
| :--- | :---: | :---: | :--- | :---: |
| **`SCRUM-575`** | Low | `To Do` | `[E25.1][m2_03_referral_screen_test] 10 cảnh báo lint avoid_relative_lib_imports và cảnh báo hit-test tap() ngoài khung nhìn` | `TC-08` |
