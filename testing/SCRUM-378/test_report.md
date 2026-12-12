# Test Report — SCRUM-378: [E25.1] Kiểm thử chức năng link giới thiệu sau khảo sát

- **Story cha:** SCRUM-180 (`[E25.1] Link giới thiệu sau khảo sát`)
- **Task code liên quan:** SCRUM-281 (Dev: Dang Ngoc Chau)
- **Loại kiểm thử:** Black-box thủ công trên ứng dụng chạy thật (`qa-bb`)
- **Môi trường:** `origin/dev@b913764`, Backend `http://localhost:8080` + Flutter Web `http://localhost:3000` + Supabase Postgres thật.
- **Tester:** Dong Gun Lê Ngô
- **Ngày thực hiện:** 12/12/2026

## 1. Tổng hợp kết quả
- **Tổng số test case:** 3
- **Pass:** 1 (`TC-BB-378-03`)
- **Fail:** 1 (`TC-BB-378-01`)
- **Blocked:** 1 (`TC-BB-378-02` — bị chặn bởi `SCRUM-599`)
- **Bug phát hiện:**
  - [SCRUM-599](https://nhom3qnu.atlassian.net/browse/SCRUM-599) (`Highest` — mới tạo, gán Dang Ngoc Chau): Bấm `"Giới thiệu bạn bè (M2-03)"` gọi `POST /api/v1/surveys/{sessionId}/referral` bị `HTTP 502 UPSTREAM_ERROR` (`PGRST100: Tên bảng/cột không hợp lệ: referralCode`), bảng `public.referrals` vẫn 0 dòng.

## 2. Danh sách ảnh bằng chứng (`testing/SCRUM-378/evidence/`)
- `tc01_m1_02_referral_entry.png`, `tc01_m2_03_referral_screen.png`, `tc02_friend_opens_ref_link.png`, `tc02_friend_completed_5star.png`, `tc03_invalid_ref_resilience.png`, `db_supabase_referrals_378.png`
