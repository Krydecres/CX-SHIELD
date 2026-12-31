# Evidence — SCRUM-410 / SCRUM-411 E12.3 API Test Results

## Test Environment
- Backend: http://localhost:8080 (Spring Boot 4.0.0)
- Business ID: fc271221-b125-4ee0-9931-4b77369ced94
- Branch ID: eb66fee8-f5fe-4c94-b0dd-931a05da6ba8
- Token: QA account (longcuongctb@gmail.com), có quyền OWNER/BRANCH_MANAGER cho business trên
- Date: 19/12/2026

## API Test Results

### 1. GET /api/v1/businesses/{id}/auto-reply-rules?branchId={id}
**Status:** 200 OK
**Response:**
```json
{
  "success": true,
  "message": "Thành công",
  "data": {
    "id": null,
    "businessId": "fc271221-b125-4ee0-9931-4b77369ced94",
    "branchId": "eb66fee8-f5fe-4c94-b0dd-931a05da6ba8",
    "enabled": false,
    "targetRating": 5,
    "ratingOnly": true,
    "minDelayMinutes": 15,
    "maxDelayMinutes": 30,
    "templateIds": [],
    "updatedAt": null
  },
  "timestamp": "2026-12-19T15:08:12.772666Z"
}
```

### 2. GET /api/v1/businesses/{id}/auto-reply-rules/templates
**Status:** 200 OK
**Response:** 3 active templates returned (THANK_YOU, IMPROVEMENT, APOLOGY)

### 3. PUT /api/v1/businesses/{id}/auto-reply-rules?branchId={id}
**Status:** 200 OK
**Request:**
```json
{"enabled": true, "minDelayMinutes": 15, "maxDelayMinutes": 30, "templateIds": ["cc8dcbc4-68d9-4cf8-829b-4c30ce5da62c"]}
```
**Response:**
```json
{
  "success": true,
  "message": "Đã lưu quy tắc tự động phản hồi 5 sao.",
  "data": {
    "id": "b068d50d-0651-446d-b799-15e1f2d8fb46",
    "businessId": "fc271221-b125-4ee0-9931-4b77369ced94",
    "branchId": "eb66fee8-f5fe-4c94-b0dd-931a05da6ba8",
    "enabled": true,
    "targetRating": 5,
    "ratingOnly": true,
    "minDelayMinutes": 15,
    "maxDelayMinutes": 30,
    "templateIds": ["cc8dcbc4-68d9-4cf8-829b-4c30ce5da62c"],
    "updatedAt": "2026-12-19T15:08:22.917700Z"
  },
  "timestamp": "2026-12-19T15:08:24.383585900Z"
}
```

### 4. POST /api/v1/businesses/{id}/auto-reply-rules/run?branchId={id}&dryRun=true
**Status:** 200 OK
**Response:**
```json
{
  "success": true,
  "message": "Thành công",
  "data": {
    "scanned": 4,
    "eligible": 0,
    "scheduled": 0,
    "replied": 0,
    "items": []
  },
  "timestamp": "2026-12-19T15:08:24.562335500Z"
}
```

### 5. Validation — Invalid delay range (minDelay > maxDelay)
**Status:** 422 Unprocessable
**Error Code:** INVALID_DELAY_RANGE

### 6. Validation — Empty templates when enabled
**Status:** 422 Unprocessable
**Error Code:** TEMPLATES_REQUIRED

## Unit Test Results
- AutoReplyServiceTest: 3 pass, 0 fail
- AutoReplyControllerTest: 2 pass, 0 fail
- Total: 5 pass, 0 fail
- Build: BUILD SUCCESS
