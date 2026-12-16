# Test Cases — SCRUM-342 ([E19.1] qa-bb — Retest Passed)

- **Story cha**: SCRUM-166 (E19.1) | **Task code**: SCRUM-269
- **Người thực hiện**: Dong Gun Lê Ngô (QA Tester)
- **Ngày retest**: 2026-12-16 | **Môi trường**: `localhost:8080` (`dev@e4e0112`) + `localhost:3000` + Supabase thật

## Danh sách Test Cases (5/5 PASS)

| Mã TC | Kịch bản kiểm thử thực tế | Kết quả thực tế sau fix (`e4e0112`) | Kết quả |
|---|---|---|---|
| TC-342-01 | OWNER mở màn D3-14 (`#/fraud`) lưu rate-limit 30/15 req/phút | Giao diện hiển thị đúng 30/15 đã lưu trên Supabase | **PASS** |
| TC-342-02 | Thêm & mở chặn IP hợp lệ `198.51.100.88` | POST 201 Created, DELETE 200 OK | **PASS** |
| TC-342-03 | Gọi API chống gian lận không có JWT | Bị chặn HTTP 401 Unauthorized | **PASS** |
| TC-342-04 | [Retest SCRUM-614] Chặn IP local rồi gọi `GET /api/v1/surveys/qr/MC-BAN846` & `POST /api/v1/feedbacks` | Cả 2 trả **HTTP 403 `IP_BLOCKED`**; sau khi mở chặn trả **HTTP 200 OK** | **PASS** |
| TC-342-05 | [Retest SCRUM-615] Gửi IP sai định dạng `"not-an-ip-abc"` | Backend trả **HTTP 400 `VALIDATION_ERROR`** (`"Địa chỉ IP không đúng định dạng IPv4 hoặc IPv6."`), không ghi rác vào DB | **PASS** |
