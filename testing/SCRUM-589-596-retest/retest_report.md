# Retest Report — SCRUM-589 → SCRUM-596 (E32.3, E33.1, E33.2, E33.3)

- **Nhánh kiểm thử lại:** `test/SCRUM-589-596-retest-e32-e33` (tạo từ `origin/dev@b682641`)
- **Tester:** Dong Gun Lê Ngô
- **Dev sửa lỗi:** Hiếu Vũ Đức (`30556b3`..`bb32a81`, `00f4807`)
- **Ngày thực hiện:** 11/12/2026

## 1. Kết quả kiểm thử lại từng Bug (8/8 PASS)

| Mã Bug | Task QA | Commit sửa | Kiểm thử xác minh (`Scrum589To596BugRetestTest`) | Kết quả | Trạng thái Jira mới |
|---|---|---|---|---|---|
| SCRUM-589 | SCRUM-504 | `30556b3` | `retestScrum589_unknownIpDoesNotTriggerFalsePositiveAnomalyWarning`: IP `null`/blank (`"Không rõ"`) không kích hoạt cảnh báo đa IP; IP thực thứ 2 vẫn kích hoạt đúng và không chứa `"Không rõ"`. | PASS | Done |
| SCRUM-590 | SCRUM-504 | `957474a` | `retestScrum590_revokeOtherSessionsRejectsMissingOrBlankSessionId`: `currentAuthSessionId` `null`/blank trả 400 `MISSING_SESSION_ID`, toàn bộ phiên được giữ nguyên. | PASS | Done |
| SCRUM-591 | SCRUM-507 | `7a84311` | `retestScrum591_helpCenterAdminEndpointsEnforcePlatformAdmin`: user thường gọi `listAll`/`create` bị chặn 403 `PLATFORM_ADMIN_REQUIRED`; `PLATFORM_ADMIN` thao tác thành công. | PASS | Done |
| SCRUM-592 | SCRUM-507 | `0b567c9` | `retestScrum592_helpCenterRejectsUnsafeVideoUrlsAndAllowsHttps`: từ chối `javascript:`, `data:`, `ftp:`, URL thiếu host bằng 400 `INVALID_VIDEO_URL` trên cả `create` và `update`; cho phép `https://`. | PASS | Done |
| SCRUM-593 | SCRUM-510 | `2adc898` | `retestScrum593And594_checklistBlocksSkippingRequiredStepsAndEnforcesManagerRoles`: bước `required=true` bị chặn khi `skipped=true` (HTTP 400); bước tùy chọn vẫn bỏ qua được. | PASS | Done |
| SCRUM-594 | SCRUM-510 | `70dc708`, `00f4807` | `retestScrum593And594_checklistBlocksSkippingRequiredStepsAndEnforcesManagerRoles`: `STAFF` bị chặn 403 khi gọi `markStep`/`reset`; `OWNER` và `BRANCH_MANAGER` thao tác bình thường. | PASS | Done |
| SCRUM-595 | SCRUM-513 | `b57a903` | `retestScrum595And596_supportTicketOwnerReplyIsCustomerAndUnsafeAttachmentsRejected`: `OWNER` phản hồi trên ticket của mình lưu `senderType="CUSTOMER"`, giữ trạng thái `OPEN`, không tự ghi `firstResponseAt` (`responseRate = 0%`). | PASS | Done |
| SCRUM-596 | SCRUM-513 | `bb32a81` | `retestScrum595And596_supportTicketOwnerReplyIsCustomerAndUnsafeAttachmentsRejected`: từ chối `javascript:`, `data:`, chuỗi không phải URL bằng 400 `INVALID_ATTACHMENT_URL`; cho phép URL `https://`. | PASS | Done |

## 2. Kết quả kiểm thử hồi quy toàn hệ thống
- **Backend (`.\mvnw.cmd test`)**: **842/842 PASS (`BUILD SUCCESS`)** — log: `testing/SCRUM-589-596-retest/evidence/maven_retest_589_596.log`
- **Frontend (`flutter test`)**: **414/414 PASS (`All tests passed!`)** — log: `testing/SCRUM-589-596-retest/evidence/flutter_retest_589_596.log`

## 3. Kết luận
Toàn bộ **8/8 Bug** (`SCRUM-589` → `SCRUM-596`) đã được sửa triệt để, không phát sinh lỗi hồi quy. Đủ điều kiện chuyển trạng thái cả 8 Bug sang **Done**.
