# Test Report — SCRUM-324: [E20.2] Kiểm thử chức năng chuyển giọng nói thành chữ (D4-05)

## 1. Thông tin chung
- **Jira Task**: [SCRUM-324](https://nhom3qnu.atlassian.net/browse/SCRUM-324) (Story cha: [SCRUM-170](https://nhom3qnu.atlassian.net/browse/SCRUM-170))
- **Loại kiểm thử**: Kiểm thử chức năng thủ công trên ứng dụng chạy thật (`qa-bb`)
- **Người thực hiện**: Dong Gun Lê Ngô
- **Thời gian**: 12/12/2026 13:40–13:43 (GMT+7)
- **Môi trường**: Nhánh `dev` (`b913764`), Spring Boot `http://localhost:8080` + Flutter Web `http://localhost:3000` + Supabase Postgres thật (`rpfuwnwanlbovozkykee`)

## 2. Tổng hợp kết quả
| Chỉ số | Giá trị |
| :--- | :--- |
| Tổng số Test Case | **4** |
| Pass | **1** |
| Fail | **2** |
| Blocked | **1** |
| Tỷ lệ Pass | **25%** |
| Bug mới phát hiện | **1** ([SCRUM-604](https://nhom3qnu.atlassian.net/browse/SCRUM-604) — Priority: `High`) |
| Bug phụ thuộc chặn luồng | **2** ([SCRUM-598](https://nhom3qnu.atlassian.net/browse/SCRUM-598), [SCRUM-601](https://nhom3qnu.atlassian.net/browse/SCRUM-601)) |

## 3. Phân tích lỗi phát hiện trên ứng dụng thật
- **Bug [SCRUM-604](https://nhom3qnu.atlassian.net/browse/SCRUM-604)** *(Gán Long Quốc Cường — `SCRUM-263`)*:
  - Màn chi tiết khiếu nại D4-05 (`complaint_detail_page.dart:347-354`) chỉ hiển thị văn bản `transcriptText` thuần gửi từ client, **không có trình phát âm thanh (`voiceRecordUrl`)** và **không hiển thị `sttStatus`**.
  - Backend (`FeedbackServiceImpl.java:121`) không có engine Speech-to-Text thật chuyển đổi audio sang văn bản.
  - Đối chiếu trực tiếp `public.feedbacks` trên Supabase Postgres thật: 100% các bản ghi đều có `voice_record_url = NULL`.
- **Chặn luồng E2E từ đầu vào**:
  - [SCRUM-601](https://nhom3qnu.atlassian.net/browse/SCRUM-601): Màn M1-04 chưa ghi âm/tải file audio trên Chrome Web.
  - [SCRUM-598](https://nhom3qnu.atlassian.net/browse/SCRUM-598): `POST /api/v1/feedbacks` trả `500 INTERNAL_ERROR` do thiếu `RECAPTCHA_SECRET_KEY`.

## 4. Danh mục bằng chứng (`testing/SCRUM-324/evidence/`)
- `tc01_complaints_list.png` — Màn D4-04 Khiếu nại nội bộ tải thành công (`200 OK`).
- `db_supabase_feedbacks_stt_324.png` — Đối chiếu bảng `public.feedbacks` trên Supabase Postgres thật (`voice_record_url = NULL` trên toàn bộ bản ghi).

## 5. Kết luận
- **KHÔNG ĐẠT / BỊ CHẶN (1 PASS / 2 FAIL / 1 BLOCKED)** — Chuyển trạng thái Jira `SCRUM-324` sang **`Blocked`** chờ khắc phục `SCRUM-604`, `SCRUM-601` và `SCRUM-598` để retest với đoạn ghi âm thật.
