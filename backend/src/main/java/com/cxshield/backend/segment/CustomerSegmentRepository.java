package com.cxshield.backend.segment;

import com.cxshield.backend.entity.Feedback;
import com.cxshield.backend.supabase.SupabaseAdminClient;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Repository;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Repository
public class CustomerSegmentRepository {

    private static final ParameterizedTypeReference<List<CustomerSegment>> SEGMENT_ROWS =
            new ParameterizedTypeReference<>() {};
    private static final ParameterizedTypeReference<List<Feedback>> FEEDBACK_ROWS =
            new ParameterizedTypeReference<>() {};

    private final SupabaseAdminClient supabase;

    public CustomerSegmentRepository(SupabaseAdminClient supabase) {
        this.supabase = supabase;
    }

    public List<CustomerSegment> findBySegment(UUID businessId, UUID branchId, CustomerSegmentType segment) {
        Map<String, String> filters = new LinkedHashMap<>();
        if (businessId != null) {
            filters.put("business_id", "eq." + businessId);
        }
        if (branchId != null) {
            filters.put("branch_id", "eq." + branchId);
        }
        if (segment != null) {
            filters.put("segment", "eq." + segment.name());
        }
        filters.put("order", "last_interaction_at.desc");
        return supabase.select("customer_segments", filters, SEGMENT_ROWS);
    }

    public Optional<CustomerSegment> findById(UUID id) {
        if (id == null) {
            return Optional.empty();
        }
        return supabase.select("customer_segments", Map.of("id", "eq." + id), SEGMENT_ROWS)
                .stream()
                .findFirst();
    }

    public List<Feedback> findComplaintsByCustomer(UUID businessId, UUID customerId, String customerPhone) {
        Map<String, String> filters = new LinkedHashMap<>();
        if (businessId != null) {
            filters.put("business_id", "eq." + businessId);
        }
        if (customerId != null) {
            filters.put("customer_id", "eq." + customerId);
        } else if (customerPhone != null && !customerPhone.isBlank()) {
            filters.put("customer_phone", "eq." + customerPhone.trim());
        } else {
            return List.of();
        }
        filters.put("order", "submitted_at.desc");
        return supabase.select("feedbacks", filters, FEEDBACK_ROWS);
    }
}
