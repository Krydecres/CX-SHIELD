# Test Cases — SCRUM-520: [E34.2] Kiểm thử chức năng đo lường chỉ số NPS

- **Jira Ticket:** `SCRUM-520`
- **Story cha:** `SCRUM-489` (`[E34.2] Đo lường chỉ số NPS`)
- **Công cụ:** Flutter Web + API, backend `http://localhost:8080`
- **Thư mục bằng chứng:** `testing/SCRUM-520/evidence/`

## 1. Bảng Test Cases

| ID | Nhóm | Tên test case | Kết quả mong đợi | Kết quả thực tế | Trạng thái | Bằng chứng |
|:---|:---|:---|:---|:---|:---:|:---|
| **TC-01** | Chức năng | NPS analytics page render | Page hiển thị NPS score, branch comparison, period filter | Render OK | **PASS** | `evidence/TC-01_PASS.txt` |
| **TC-02** | Chức năng | NPS score calculation display | NPS score hiển thị đúng theo dữ liệu | Đúng | **PASS** | `evidence/TC-01_PASS.txt` |

## 2. Bảng tổng hợp kết quả
- **Tổng số Test Case:** 2
- **PASS:** 2 (100%)
- **FAIL:** 0
- **BLOCKED:** 0

## 3. Link GitHub
- Test scripts: `frontend/test/e34_2_nps_analytics_test.dart`
- CI: https://github.com/Krydecres/CX-SHIELD/pull/143