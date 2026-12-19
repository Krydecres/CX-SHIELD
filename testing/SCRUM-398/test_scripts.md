# Test Scripts — SCRUM-398: Kiểm thử mã nguồn cảnh báo khẩn (qa-wb)

## 1. Lệnh chạy unit test backend (đã thực thi)

```powershell
# Tại thư mục CX-SHIELD/backend
cd backend
.\mvnw.cmd test "-Dtest=UrgentAlertServiceTest"
```

**Kết quả thực thi (2026-12-18 01:53:54+07:00):**
```
Tests run: 8, Failures: 0, Errors: 0, Skipped: 0
BUILD SUCCESS
```

## 2. Lệnh chạy toàn bộ verify (bao gồm test)

```powershell
cd backend
.\mvnw.cmd verify
```

## 3. Script kiểm tra source (pseudo-code cho QA)

```java
// TC-01: Kiểm tra phân quyền endpoint
@Test
void urgentAlertEndpointsRequireAuth() {
    // GET /urgent-alerts yêu cầu JWT + requireMember (line 38)
    // POST /{feedbackId}/acknowledge yêu cầu JWT + requireMember (line 46)
    // GET/PUT /settings, POST /settings/test yêu cầu JWT + requireManager (line 54,60,66)
}

// TC-02: Kiểm tra normalizePhones
@Test
void normalizePhonesRejectsInvalid() {
    assertThrows(ApiException.class, () -> UrgentAlertService.normalizePhones(List.of("abc")));
    assertEquals(List.of("0901234567"), UrgentAlertService.normalizePhones(List.of("+84901234567")));
}

// TC-06: Quét không có secret trong code
// Quét git diff SCRUM-288 tìm: SERVICE_ROLE, sk_, secret, password, Bearer, eyJ
```

## 4. Kết quả chạy (đã thực thi)

| Script | Lệnh | Kết quả | Ghi chú |
|:---|:---|:---:|:---|
| UrgentAlertServiceTest | `.\mvnw.cmd test -Dtest=UrgentAlertServiceTest` | **8/8 PASS** | BUILD SUCCESS, 2026-12-18 01:53:54 |
