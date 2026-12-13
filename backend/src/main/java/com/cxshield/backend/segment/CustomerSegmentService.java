package com.cxshield.backend.segment;

import com.cxshield.backend.account.AccountRepository;
import com.cxshield.backend.account.AccountRepository.BranchRow;
import com.cxshield.backend.common.ApiException;
import com.cxshield.backend.entity.Feedback;
import com.cxshield.backend.segment.dto.CustomerSegmentDtos.CustomerComplaintItemDto;
import com.cxshield.backend.segment.dto.CustomerSegmentDtos.CustomerSegmentItemDto;
import com.cxshield.backend.segment.dto.CustomerSegmentDtos.CustomerSegmentPageResponse;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Locale;
import java.util.UUID;

@Service
public class CustomerSegmentService {

    private final AccountRepository accountRepository;
    private final CustomerSegmentRepository segmentRepository;

    public CustomerSegmentService(AccountRepository accountRepository,
                                  CustomerSegmentRepository segmentRepository) {
        this.accountRepository = accountRepository;
        this.segmentRepository = segmentRepository;
    }

    public CustomerSegmentPageResponse listSegments(String token,
                                                  UUID branchId,
                                                  CustomerSegmentType segment,
                                                  String search,
                                                  int page,
                                                  int size) {
        UUID businessId = resolveBusinessId(token, branchId);
        int safePage = Math.max(0, page);
        int safeSize = Math.min(Math.max(1, size), 100);

        List<CustomerSegment> all = segmentRepository.findBySegment(businessId, branchId, segment);
        String query = search == null ? "" : search.trim().toLowerCase(Locale.ROOT);
        List<CustomerSegment> filtered = query.isEmpty()
                ? all
                : all.stream()
                        .filter(item -> containsIgnoreCase(item.getCustomerName(), query)
                                || containsIgnoreCase(item.getCustomerPhone(), query))
                        .toList();

        long totalElements = filtered.size();
        int totalPages = totalElements == 0 ? 0 : (int) Math.ceil((double) totalElements / safeSize);
        long offset = (long) safePage * safeSize;
        int fromIndex = (int) Math.min(offset, filtered.size());
        int toIndex = (int) Math.min(offset + safeSize, filtered.size());

        List<CustomerSegmentItemDto> items = filtered.subList(fromIndex, toIndex).stream()
                .map(this::toItemDto)
                .toList();

        return new CustomerSegmentPageResponse(items, safePage, safeSize, totalElements, totalPages);
    }

    public List<CustomerComplaintItemDto> getComplaintHistory(String token, UUID segmentId) {
        if (segmentId == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_SEGMENT_ID", "Thiếu mã khách hàng phân nhóm.");
        }
        CustomerSegment segment = segmentRepository.findById(segmentId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "SEGMENT_NOT_FOUND",
                        "Không tìm thấy khách hàng phân nhóm."));

        UUID businessId = resolveBusinessId(token, segment.getBranchId());
        if (businessId != null && segment.getBusinessId() != null && !businessId.equals(segment.getBusinessId())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "FORBIDDEN",
                    "Bạn không có quyền xem lịch sử khiếu nại của khách hàng này.");
        }

        List<Feedback> feedbacks = segmentRepository.findComplaintsByCustomer(
                segment.getBusinessId(), segment.getCustomerId(), segment.getCustomerPhone());

        return feedbacks.stream()
                .map(f -> new CustomerComplaintItemDto(
                        f.getId(),
                        f.getBranchId(),
                        f.getCommentText(),
                        f.getStatus(),
                        f.getUrgencyLevel(),
                        f.isUrgentCallback(),
                        f.getSubmittedAt()))
                .toList();
    }

    private UUID resolveBusinessId(String token, UUID branchId) {
        if (branchId == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "BRANCH_ID_REQUIRED",
                    "Vui lòng chọn chi nhánh để xem danh sách khách hàng phân nhóm.");
        }
        BranchRow branch = accountRepository.findBranch(token, branchId)
                .orElseThrow(() -> new ApiException(HttpStatus.FORBIDDEN, "FORBIDDEN",
                        "Bạn không có quyền truy cập chi nhánh này."));
        return branch.businessId();
    }

    private CustomerSegmentItemDto toItemDto(CustomerSegment s) {
        return new CustomerSegmentItemDto(
                s.getId(),
                s.getBranchId(),
                s.getCustomerId(),
                s.getCustomerName(),
                s.getCustomerPhone(),
                s.getSegment(),
                s.getLastRating(),
                s.getComplaintCount(),
                s.getLastInteractionAt()
        );
    }

    private static boolean containsIgnoreCase(String value, String query) {
        return value != null && value.toLowerCase(Locale.ROOT).contains(query);
    }
}
