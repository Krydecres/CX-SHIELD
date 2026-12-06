package com.cxshield.backend.segment;

import com.cxshield.backend.common.ApiResponse;
import com.cxshield.backend.segment.dto.CustomerSegmentDtos.CustomerComplaintItemDto;
import com.cxshield.backend.segment.dto.CustomerSegmentDtos.CustomerSegmentPageResponse;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/customer-segments")
public class CustomerSegmentController {

    private final CustomerSegmentService segmentService;

    public CustomerSegmentController(CustomerSegmentService segmentService) {
        this.segmentService = segmentService;
    }

    @GetMapping
    public ApiResponse<CustomerSegmentPageResponse> list(
            @AuthenticationPrincipal Jwt jwt,
            @RequestParam(required = false) UUID branchId,
            @RequestParam(required = false) CustomerSegmentType segment,
            @RequestParam(required = false) String search,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.success(segmentService.listSegments(
                jwt.getTokenValue(), branchId, segment, search, page, size));
    }

    @GetMapping("/{segmentId}/complaints")
    public ApiResponse<List<CustomerComplaintItemDto>> complaints(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID segmentId) {
        return ApiResponse.success(segmentService.getComplaintHistory(jwt.getTokenValue(), segmentId));
    }
}
