# Báo cáo lỗi — nhân đôi tiền tố `/api/v1` trong lời gọi API

**Ngày:** 08/12/2026  
**Mức độ:** Cao — 3 màn hình không dùng được, 3 màn hình khác lỗi khi bấm vào  
**Người phát hiện:** Hieu (Hieucodevip1)  
**Trạng thái:** Chưa sửa — chờ người phụ trách từng module xử lý

---

## 1. Triệu chứng

Mở **Quản lý mã QR (D3-10)**, **Thương hiệu khảo sát (D3-06)**, **Khách hàng phân nhóm (D4-09)**, màn hình hiện:

```
Đã xảy ra lỗi máy chủ: No static resource api/v1/api/v1/qr-codes
for request '/api/v1/api/v1/qr-codes'.
```

Đường dẫn trong thông báo bị **lặp `/api/v1` hai lần**.

---

## 2. Nguyên nhân gốc

`ApiClient` đã tự ghép tiền tố `/api/v1`:

```dart
// frontend/lib/core/api/api_client.dart
final request = http.Request(method, Uri.parse('$_baseUrl/api/v1$path'))
```

Vì vậy người gọi **chỉ được truyền phần sau tiền tố**:

```dart
api.get('/qr-codes')        // ✅  → http://localhost:8080/api/v1/qr-codes
api.get('/api/v1/qr-codes') // ❌  → http://localhost:8080/api/v1/api/v1/qr-codes
```

Khi đường dẫn bị lặp, Spring Boot không khớp được controller nào nên rơi xuống  
static resource handler và trả về `500 No static resource ...`.

**Lưu ý:** đây **không phải** lỗi thiếu bảng Supabase. Nếu thiếu bảng, backend trả  
mã Postgres `42P01` / `PGRST205`, không phải "No static resource".

---

## 3. Danh sách cần sửa (theo người phụ trách)

### 3.1. NgokChou — 4 file, 15 dòng

Quy ước `/api/v1` có từ commit `9d0a904` (03/11, SCRUM-203/207). Cả 4 file dưới  
đều tạo **sau** mốc đó nên dùng sai ngay từ commit đầu tiên.

**`frontend/lib/features/d3_10_qr_management/qr_management_api.dart`** — SCRUM-277 (D3-10)

| Dòng | Hiện tại                                              | Sửa thành                    |
| ---- | ----------------------------------------------------- | ---------------------------- |
| 24   | `'/api/v1/qr-codes'`                                  | `'/qr-codes'`                |
| 49   | `_client.post('/api/v1/qr-codes', body)`              | `'/qr-codes'`                |
| 68   | `_client.put('/api/v1/qr-codes/$id', body)`           | `'/qr-codes/$id'`            |
| 76   | `_client.put('/api/v1/qr-codes/$id/status', …)`       | `'/qr-codes/$id/status'`     |
| 81   | `_client.post('/api/v1/qr-codes/$id/regenerate', {})` | `'/qr-codes/$id/regenerate'` |
| 86   | `_client.delete('/api/v1/qr-codes/$id')`              | `'/qr-codes/$id'`            |

**`frontend/lib/features/d3_06_brand_settings/brand_settings_api.dart`** — SCRUM-276

| Dòng | Hiện tại                                                       | Sửa thành                                  |
| ---- | -------------------------------------------------------------- | ------------------------------------------ |
| 15   | `_api.get('/api/v1/businesses/$businessId/brand-settings')`    | `'/businesses/$businessId/brand-settings'` |
| 25   | `_api.put('/api/v1/businesses/$businessId/brand-settings', …)` | `'/businesses/$businessId/brand-settings'` |

**`frontend/lib/features/d4_09_customer_segments/customer_segment_service.dart`** — SCRUM-280

| Dòng | Hiện tại                                                      | Sửa thành                                    |
| ---- | ------------------------------------------------------------- | -------------------------------------------- |
| 30   | `Uri(path: '/api/v1/customer-segments', …)`                   | `Uri(path: '/customer-segments', …)`         |
| 37   | `_api.get('/api/v1/customer-segments/$segmentId/complaints')` | `'/customer-segments/$segmentId/complaints'` |

**`frontend/lib/features/d5_13_api_keys/api_keys_api.dart`** — SCRUM-282

| Dòng | Hiện tại                                                       | Sửa thành                           |
| ---- | -------------------------------------------------------------- | ----------------------------------- |
| 14   | `'/api/v1/businesses/$businessId/branches/$branchId/api-keys'` | `'/businesses/…/api-keys'`          |
| 27   | `'/api/v1/businesses/…/api-keys'`                              | `'/businesses/…/api-keys'`          |
| 39   | `'/api/v1/businesses/…/api-keys/$keyId/revoke'`                | `'/businesses/…/revoke'`            |
| 51   | `'/api/v1/businesses/…/api-keys/$keyId/regenerate'`            | `'/businesses/…/regenerate'`        |
| 63   | `'/api/v1/businesses/…/api-keys/logs?limit=$limit'`            | `'/businesses/…/logs?limit=$limit'` |

> Cách sửa nhanh cho cả 4 file: xoá chuỗi `/api/v1` ở đầu mọi đường dẫn truyền  
> vào `ApiClient`. Không đổi gì khác.

---

### 3.2. cuongpipe — 1 dòng

**`frontend/lib/core/services/survey_api_service.dart:339`** — E25.1 (M2-03)

```dart
// hiện tại
'${ApiConstants.baseUrl}/api/v1/surveys/$sessionId/referral'

// sửa thành
'${ApiConstants.baseUrl}/surveys/$sessionId/referral'
```

Vì `ApiConstants.baseUrl` **đã bao gồm** `/api/v1`:

```dart
// frontend/lib/core/constants/api_constants.dart:5
defaultValue: 'http://localhost:8080/api/v1',
```

Các endpoint khác trong cùng file đều đúng (`'$baseUrl/surveys/qr'`), chỉ dòng 339 bị lặp.

---

### 3.3. LeNgoDongGun — 1 lỗi khác (không phải lặp tiền tố)

**`frontend/lib/features/d5_10_billing/billing_api.dart:59-63`**

```dart
String invoicePdfUrl(String businessId, String invoiceId) =>
    '/api/v1/businesses/$businessId/invoices/$invoiceId/pdf';
```

Hai vấn đề:

1. Trả về **đường dẫn tương đối** (không có host), nhưng nơi dùng lại gọi  
   `launchUrl(Uri.parse(url))` → không mở được gì.
2. Nếu đổi sang `ApiClient.getBytes()` thì lại lặp `/api/v1` như mục 3.1.

Đề xuất sửa thành URL tuyệt đối:

```dart
import '../../core/config/app_config.dart';

String invoicePdfUrl(String businessId, String invoiceId) =>
    '${AppConfig.apiBaseUrl}/api/v1/businesses/$businessId/invoices/$invoiceId/pdf';

String invoiceXmlUrl(String businessId, String invoiceId) =>
    '${AppConfig.apiBaseUrl}/api/v1/businesses/$businessId/invoices/$invoiceId/xml';
```

Lưu ý: ở đây **giữ** `/api/v1` vì đây là URL đầy đủ mở bằng trình duyệt,  
không đi qua `ApiClient`.

---

## 4. Vì sao test vẫn xanh

Test của các module trên dùng **fake subclass**, ghi đè hàm nên không bao giờ đi  
qua HTTP thật:

```dart
class _FakeQrManagementApi extends QrManagementApi {
  _FakeQrManagementApi() : super(ApiClient());
  // override getQrCodes() → trả dữ liệu giả
}
```

Vì vậy đường dẫn sai không bị phát hiện. Đề nghị thêm test ở tầng `ApiClient`  
hoặc dùng `MockClient` kiểm tra `request.url.path`.

---

## 5. Cách kiểm chứng sau khi sửa

Chạy backend (`:8080`) rồi gọi trực tiếp bằng token thật:

```bash
# ĐÚNG — phải trả lỗi nghiệp vụ (401/403/400), KHÔNG phải 500 "No static resource"
curl -H "Authorization: Bearer $TOKEN" http://localhost:8080/api/v1/qr-codes
curl -H "Authorization: Bearer $TOKEN" http://localhost:8080/api/v1/customer-segments

# SAI (lỗi hiện tại) — trả 500 "No static resource api/v1/api/v1/..."
curl -H "Authorization: Bearer $TOKEN" http://localhost:8080/api/v1/api/v1/qr-codes
```

Kết quả đo được trên máy ngày 08/12 (token của user tạm, không phải dữ liệu thật):

| Đường dẫn                   | Mã  | Thông báo                                                         |
| --------------------------- | --- | ----------------------------------------------------------------- |
| `/api/v1/qr-codes`          | 403 | `Chỉ Chủ cơ sở hoặc Quản lý chi nhánh mới có quyền quản lý mã QR` |
| `/api/v1/customer-segments` | 400 | `Vui lòng chọn chi nhánh để xem danh sách khách hàng phân nhóm.`  |
| `/api/v1/api/v1/qr-codes`   | 500 | `No static resource api/v1/api/v1/qr-codes`                       |

Chỉ cần đường dẫn đúng trả về 403/400 thay vì 500 là đã sửa xong.

---

## 6. Ghi chú

- Backend **không có lỗi** trong cả 6 trường hợp — route đã map đúng.
- Không liên quan tới Supabase, không liên quan tới migration.
- Không cần đổi `ApiClient`: quy ước hiện tại là đúng, chỉ người gọi truyền sai.
