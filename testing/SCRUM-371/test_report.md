# Test Report — SCRUM-371: [E19.3] Kiểm thử mã nguồn tích hợp reCAPTCHA v3

- **Mã task Jira:** `SCRUM-371` (`qa-wb`, `Sau-MVP`)
- **Story cha:** `SCRUM-168` (`[E19.3] Tích hợp reCAPTCHA v3`)
- **Task code kiểm thử:** `SCRUM-279` (`origin/dev@70bcfeb`)
- **Nhánh kiểm thử:** `test/SCRUM-371-e19-3-recaptcha`
- **Người thực hiện:** Dong Gun Lê Ngô
- **Ngày lập báo cáo:** `09/12/2026`
- **Quy chuẩn áp dụng:** Test Plan CX-SHIELD v2.0 (07/12/2026)

---

## 1. Tổng hợp kết quả

| Chỉ số | Số lượng | Tỷ lệ |
| :--- | :---: | :---: |
| **Tổng số Test Case** | **8** | **100%** |
| **PASS** | **8** | **100%** |
| **FAIL** | **0** | **0%** |
| **BLOCKED** | **0** | **0%** |
| **Bug phát hiện mới** | **0** *(tái hiện lỗi biên dịch có sẵn `SCRUM-546` trên `dev`, không tạo trùng)* | — |

### Kết quả chạy lệnh thực tế
- Backend E19.3 (`RecaptchaE193SourceTest` + `RecaptchaServiceTest`): **13/13 PASS** (`BUILD SUCCESS`, 29.4s) — `evidence/TC-01_to_TC-08_backend_wb.txt`.
- Rà soát bảo mật: Không hardcode secret key, timeout mạng cấu hình chuẩn (3s connect / 5s read), kiểm tra đủ `success`, `action`, `hostname`, `score >= minScore` và ghi nhận `recaptcha_score` vào `survey_sessions`.
