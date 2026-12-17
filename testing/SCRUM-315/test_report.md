# Test Report (Retest 14/12/2026) — SCRUM-315: [E6.3] Kiểm thử chức năng màn thu ngân đổi quà (M2-08)

## 1. Thông tin chung
- **Jira Task**: [SCRUM-315](https://nhom3qnu.atlassian.net/browse/SCRUM-315) (Story cha: [SCRUM-139](https://nhom3qnu.atlassian.net/browse/SCRUM-139))
- **Loại kiểm thử**: Retest kiểm thử chức năng trên ứng dụng chạy thật (`qa-bb`)
- **Người thực hiện**: Dong Gun Lê Ngô — **14/12/2026 16:01–16:04 (GMT+7)**
- **Môi trường**: Nhánh `dev` (`fac0407`), Spring Boot `http://localhost:8080` + Flutter Web `http://localhost:3000` + Supabase Postgres thật

## 2. Tổng hợp kết quả Retest
| Chỉ số | Giá trị |
| :--- | :--- |
| Tổng số Test Case | **5** |
| Pass | **3** (bao gồm **luồng chính đổi voucher thật `R8RHDFN753` PASS 100%**) |
| Fail | **2** (`TC-BB-315-04`, `TC-BB-315-05` — chỉ sai mã lỗi HTTP 502 thay vì 404/409) |
| Bug cũ đã đóng | **[SCRUM-602](https://nhom3qnu.atlassian.net/browse/SCRUM-602)** -> **`Done`** |
| Bug mới (Medium) | **[SCRUM-612](https://nhom3qnu.atlassian.net/browse/SCRUM-612)** (`P0001 -> 502` thay vì `404/409`) |

## 3. Kết luận
- Luồng chính thu ngân đổi voucher thật (`R8RHDFN753`) đã thông suốt, ghi dữ liệu thật xuống `public.voucher_redemptions` (`67f98720-aef2-4064-921a-0be63fdd764b`) và chặn đổi trùng ở DB.
- Mở khóa `SCRUM-315` từ `Blocked` -> **`In Review`** (đã tách lỗi ánh xạ mã lỗi `P0001 -> 502` sang Bug Medium `SCRUM-612`).
