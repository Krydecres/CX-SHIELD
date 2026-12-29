# Test Cases — SCRUM-519: [E34.2] Kiểm thử mã nguồn đo lường chỉ số NPS

- **Jira Ticket:** `SCRUM-519`
- **Story cha:** `SCRUM-489` (`[E34.2] Đo lường chỉ số NPS`)
- **Công cụ:** JUnit + Mockito (backend unit test), Maven
- **Thư mục bằng chứng:** `testing/SCRUM-519/evidence/`

## 1. Bảng Test Cases

| ID | Nhóm | Tên test case | Kết quả mong đợi | Kết quả thực tế | Trạng thái | Bằng chứng |
|:---|:---|:---|:---|:---|:---:|:---|
| **TC-01** | Unit | NPS calculation: promoters-detractors / total * 100 | NPS score = 25 (2 promoters, 1 passive, 1 detractor) | NPS = 25 | **PASS** | `evidence/TC-01_PASS.txt` |
| **TC-02** | Unit | Branch comparison: NPS per branch | Branch Q1 NPS=100, Branch Q3 NPS=-50 | Đúng | **PASS** | `evidence/TC-01_PASS.txt` |

## 2. Bảng tổng hợp kết quả
- **Tổng số Test Case:** 2
- **PASS:** 2 (100%)
- **FAIL:** 0
- **BLOCKED:** 0

## 3. Link GitHub
- Test scripts: `backend/src/test/java/com/cxshield/backend/nps/NpsServiceTest.java`
- CI: https://github.com/Krydecres/CX-SHIELD/pull/143