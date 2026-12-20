# Test Scripts — SCRUM-398: Kiểm thử mã nguồn cảnh báo khẩn (qa-wb)

- **Jira Ticket:** `SCRUM-398` (Nhãn: `qa-wb`, `Sau-MVP`)
- **Task code:** `SCRUM-288` (Phạm Hữu Đức)
- **Công cụ:** Postman, Backend `http://localhost:8080`, token JWT thật từ `localStorage['flutter.cxshield.backend_auth']`
- **Thư mục:** `testing/SCRUM-398/postman/`

---

## 1. Postman Collection (gợi ý)

Tạo file `cx_shield_scrum398_environment.json` và `cx_shield_scrum398_collection.json` trong thư mục `postman/`.

### Environment variables
| Biến | Giá trị mẫu |
|---|---|
| `base_url` | `http://localhost:8080` |
| `business_id` | `fc271221-b125-4ee0-9931-4b77369ced94` |
| `branch_id` | `eb66fee8-f5fe-4c94-b0dd-931a05da6ba8` |
| `access_token` | `<JWT thật từ localStorage flutter.cxshield.backend_auth>` |

### Các request cần có

| # | Phương thức | Đường dẫn | Body | Mục đích |
|---|---|---|---|---|
| 1 | GET | `/api/v1/businesses/{business_id}/branches/{branch_id}/urgent-alerts/settings` | — | Xem cấu hình hiện tại |
| 2 | PUT | `/api/v1/businesses/{business_id}/branches/{branch_id}/urgent-alerts/settings` | 6 field editable | Lưu cấu hình (TC-09) |
| 3 | PUT | `/api/v1/businesses/{business_id}/branches/{branch_id}/urgent-alerts/settings` | phones=["abc"] | Validation số sai (TC-03) |
| 4 | PUT | `/api/v1/businesses/{business_id}/branches/{branch_id}/urgent-alerts/settings` | phones=[] + enabled=true | Bỏ trống SĐT (TC-03) |
| 5 | PUT | `/api/v1/businesses/{business_id}/branches/{branch_id}/urgent-alerts/settings` | 6 số, không chọn kênh | Không chọn kênh (TC-03) |
| 6 | POST | `/api/v1/businesses/{business_id}/branches/{branch_id}/urgent-alerts/settings/test` | — | Gửi thử cảnh báo |
| 7 | GET | `/api/v1/businesses/{business_id}/branches/{branch_id}/urgent-alerts?openOnly=true&days=7` | — | Danh sách cảnh báo |
| 8 | POST | `/api/v1/businesses/{business_id}/branches/{branch_id}/urgent-alerts/{feedback_id}/acknowledge` | `{"note":"QA da xu ly"}` | ACK cảnh báo (TC-08) |

---

## 2. Các test case automation (nếu có)

Không có script automation riêng cho qa-wb. Kiểm thử mã nguồn thực hiện bằng:
- Đọc code PR trên GitHub Files changed
- Chạy unit test backend: `cd backend && ./mvnw test`
- Chạy unit test frontend: `cd frontend && flutter test`
- Gọi API bằng Postman theo bảng trên

---

## 3. Bằng chứng cần thu thập

| Test case | Bằng chứng |
|---|---|
| TC-01 | Ảnh terminal `./mvnw test` tổng kết `Tests run: N, Failures: 0` |
| TC-02 | Ảnh diff PR thấy `guard.requireManager`/`requireMember` |
| TC-03 | Ảnh Postman thấy mã trạng thái 400 + body `URGENT_PHONE_INVALID` |
| TC-04 | Ảnh Postman thấy mã trạng thái 400/403/404 |
| TC-05 | Ảnh diff PR không tìm thấy `SUPABASE_SERVICE_ROLE_KEY`/`SMS_API_KEY` |
| TC-06 | Ảnh diff PR tên class/package đúng quy ước |
| TC-07 | Ảnh GitHub Actions Check xanh cả 3 job |
| TC-08 | Ảnh file `database/n4_canh_bao.sql` thấy enum `delivery_status` có/không có `DELIVERED` |
| TC-09 | Ảnh Postman PUT 6 field nhận 200 (hoặc 400 nếu chưa fix) |
| TC-10 | Ảnh comment review trên PR |

---

## 4. Comment mẫu dán lên Jira (SCRUM-398)

```
Kiểm thử SCRUM-398 (qa-wb, E26.2 X4-03) cập nhật 18/12/2026.

Tổng: 10 TC — PASS ? | FAIL ? | BLOCKED ? | SKIP ?
Bug app thật: ? (xem BUG-399-01, BUG-399-02 nếu vẫn tồn tại trên source)

Link artifacts: testing/SCRUM-398/
CI: <link GitHub Actions>
PR: <link pull request SCRUM-288>
```
