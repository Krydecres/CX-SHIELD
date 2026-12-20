# Test Scripts — SCRUM-428: Kiểm thử mã nguồn ví voucher & lịch sử khảo sát (qa-wb)

## 1. Lệnh chạy unit test backend (đã thực thi)

```powershell
# Tại thư mục CX-SHIELD/backend
cd backend
.\mvnw.cmd test "-Dtest=ThankYouRewardServiceTest"
```

**Kết quả thực thi (2026-12-18 01:54:33+07:00):**
```
Tests run: 11, Failures: 0, Errors: 0, Skipped: 0
BUILD SUCCESS
```

## 2. Lệnh chạy toàn bộ verify (bao gồm test)

```powershell
cd backend
.\mvnw.cmd verify
```

## 3. Script kiểm tra source (pseudo-code cho QA)

```java
// TC-01: Kiểm tra claimReward chỉ trả voucher active của customer
@Test
void claimRewardReturnsOnlyActiveVoucherForCustomer() {
    // given: customerId có voucher active và voucher hết hạn
    // when: gọi claimReward(customerId, rewardId)
    // then: chỉ trả voucher có status ACTIVE và chưa hết hạn
}

// TC-04: Kiểm tra phân quyền khách chỉ xem voucher của mình
@Test
void customerOnlySeesOwnVouchers() {
    // given: customer A và customer B khác business
    // when: customer A gọi API xem voucher
    // then: chỉ thấy voucher của customer A
}

// TC-06: Quét không có secret trong code
// Quét git diff SCRUM-298 tìm: SERVICE_ROLE, sk_, secret, password, Bearer, eyJ
```

## 4. Kết quả chạy (đã thực thi)

| Script | Lệnh | Kết quả | Ghi chú |
|:---|:---|:---:|:---|
| ThankYouRewardServiceTest | `.\mvnw.cmd test -Dtest=ThankYouRewardServiceTest` | **11/11 PASS** | BUILD SUCCESS, 2026-12-18 01:54:33 |
