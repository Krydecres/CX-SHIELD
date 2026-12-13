package com.cxshield.backend.segment;

import com.cxshield.backend.account.AccountRepository;
import com.cxshield.backend.account.AccountRepository.BranchRow;
import com.cxshield.backend.common.ApiException;
import com.cxshield.backend.entity.Feedback;
import com.cxshield.backend.segment.dto.CustomerSegmentDtos.CustomerComplaintItemDto;
import com.cxshield.backend.segment.dto.CustomerSegmentDtos.CustomerSegmentPageResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class CustomerSegmentServiceTest {

    private AccountRepository accountRepository;
    private CustomerSegmentRepository segmentRepository;
    private CustomerSegmentService service;

    private final UUID businessId = UUID.randomUUID();
    private final UUID branchId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        accountRepository = mock(AccountRepository.class);
        segmentRepository = mock(CustomerSegmentRepository.class);
        service = new CustomerSegmentService(accountRepository, segmentRepository);

        when(accountRepository.findBranch("token", branchId))
                .thenReturn(Optional.of(new BranchRow(branchId, businessId, "Chi nhánh 1", null, null, null, null, null)));
    }

    @Test
    void listSegments_filtersBySearchAndPaginates() {
        CustomerSegment s1 = segment("Nguyễn Văn A", "0901111111", CustomerSegmentType.PROMOTERS, 5, 0);
        CustomerSegment s2 = segment("Trần Thị B", "0902222222", CustomerSegmentType.PROMOTERS, 4, 0);
        CustomerSegment s3 = segment("Nguyễn Văn C", "0903333333", CustomerSegmentType.PROMOTERS, 5, 0);

        when(segmentRepository.findBySegment(businessId, branchId, CustomerSegmentType.PROMOTERS))
                .thenReturn(List.of(s1, s2, s3));

        CustomerSegmentPageResponse result = service.listSegments(
                "token", branchId, CustomerSegmentType.PROMOTERS, "Nguyễn", 0, 1);

        assertEquals(2, result.totalElements());
        assertEquals(2, result.totalPages());
        assertEquals(1, result.items().size());
        assertEquals("Nguyễn Văn A", result.items().get(0).customerName());
    }

    @Test
    void listSegments_returnsEmptyWhenNoData() {
        when(segmentRepository.findBySegment(businessId, branchId, CustomerSegmentType.DETRACTORS))
                .thenReturn(List.of());

        CustomerSegmentPageResponse result = service.listSegments(
                "token", branchId, CustomerSegmentType.DETRACTORS, null, 0, 20);

        assertTrue(result.items().isEmpty());
        assertEquals(0, result.totalElements());
        assertEquals(0, result.totalPages());
    }

    @Test
    void listSegments_handlesHugePageWithoutIntegerOverflow() {
        CustomerSegment s1 = segment("Nguyễn Văn A", "0901111111", CustomerSegmentType.PROMOTERS, 5, 0);
        when(segmentRepository.findBySegment(businessId, branchId, null))
                .thenReturn(List.of(s1));

        CustomerSegmentPageResponse result = service.listSegments(
                "token", branchId, null, null, Integer.MAX_VALUE, 20);

        assertTrue(result.items().isEmpty());
        assertEquals(1, result.totalElements());
        assertEquals(1, result.totalPages());
        assertEquals(Integer.MAX_VALUE, result.page());
    }

    @Test
    void listSegments_throwsForbiddenWhenBranchNotAccessible() {
        UUID otherBranch = UUID.randomUUID();
        when(accountRepository.findBranch("token", otherBranch)).thenReturn(Optional.empty());

        ApiException ex = assertThrows(ApiException.class, () ->
                service.listSegments("token", otherBranch, CustomerSegmentType.PROMOTERS, null, 0, 20));

        assertEquals(HttpStatus.FORBIDDEN, ex.getStatus());
    }

    @Test
    void getComplaintHistory_returnsComplaintsForCustomer() {
        UUID segmentId = UUID.randomUUID();
        UUID customerId = UUID.randomUUID();
        CustomerSegment seg = segment("Lê Văn D", "0904444444", CustomerSegmentType.DETRACTORS, 2, 1);
        seg.setId(segmentId);
        seg.setCustomerId(customerId);

        Feedback feedback = new Feedback();
        feedback.setId(UUID.randomUUID());
        feedback.setBranchId(branchId);
        feedback.setCommentText("Món ăn lên chậm");
        feedback.setStatus("NEW");
        feedback.setUrgencyLevel(2);
        feedback.setUrgentCallback(true);

        when(segmentRepository.findById(segmentId)).thenReturn(Optional.of(seg));
        when(segmentRepository.findComplaintsByCustomer(businessId, customerId, "0904444444"))
                .thenReturn(List.of(feedback));

        List<CustomerComplaintItemDto> history = service.getComplaintHistory("token", segmentId);

        assertEquals(1, history.size());
        assertEquals("Món ăn lên chậm", history.get(0).commentText());
        assertTrue(history.get(0).urgentCallback());
    }

    @Test
    void getComplaintHistory_throwsNotFoundWhenSegmentMissing() {
        UUID missingId = UUID.randomUUID();
        when(segmentRepository.findById(missingId)).thenReturn(Optional.empty());

        ApiException ex = assertThrows(ApiException.class, () ->
                service.getComplaintHistory("token", missingId));

        assertEquals(HttpStatus.NOT_FOUND, ex.getStatus());
    }

    @Test
    void getComplaintHistory_throwsForbiddenWhenSegmentBelongsToOtherBusiness() {
        UUID segmentId = UUID.randomUUID();
        CustomerSegment seg = segment("Khách khác", "0905555555", CustomerSegmentType.DETRACTORS, 1, 1);
        seg.setId(segmentId);
        seg.setBusinessId(UUID.randomUUID());

        when(segmentRepository.findById(segmentId)).thenReturn(Optional.of(seg));

        ApiException ex = assertThrows(ApiException.class, () ->
                service.getComplaintHistory("token", segmentId));

        assertEquals(HttpStatus.FORBIDDEN, ex.getStatus());
    }

    private CustomerSegment segment(String name, String phone, CustomerSegmentType type, int rating, int complaints) {
        CustomerSegment s = new CustomerSegment();
        s.setId(UUID.randomUUID());
        s.setBusinessId(businessId);
        s.setBranchId(branchId);
        s.setCustomerName(name);
        s.setCustomerPhone(phone);
        s.setSegment(type);
        s.setLastRating(rating);
        s.setComplaintCount(complaints);
        s.setLastInteractionAt(Instant.now());
        return s;
    }
}
