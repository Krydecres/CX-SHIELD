package com.cxshield.backend.segment;

import com.cxshield.backend.db.Db;
import com.cxshield.backend.entity.Feedback;
import org.springframework.stereotype.Repository;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Repository
public class CustomerSegmentRepository {

    private final Db db;

    public CustomerSegmentRepository(Db db) {
        this.db = db;
    }

    public List<CustomerSegment> findBySegment(UUID businessId, UUID branchId, CustomerSegmentType segment) {
        return db.list(db.service(), CustomerSegment.class, """
                select * from customer_segments
                where (?::uuid is null or business_id = ?::uuid)
                  and (?::uuid is null or branch_id = ?::uuid)
                  and (?::text is null or segment::text = ?::text)
                order by last_interaction_at desc
                """, businessId, businessId, branchId, branchId,
                segment == null ? null : segment.name(), segment == null ? null : segment.name());
    }

    public Optional<CustomerSegment> findById(UUID id) {
        if (id == null) {
            return Optional.empty();
        }
        return db.one(db.service(), CustomerSegment.class, "select * from customer_segments where id = ?", id);
    }

    public List<Feedback> findComplaintsByCustomer(UUID businessId, UUID customerId, String customerPhone) {
        if (customerId == null && (customerPhone == null || customerPhone.isBlank())) {
            return List.of();
        }
        if (customerId != null) {
            return db.list(db.service(), Feedback.class, """
                    select * from feedbacks
                    where (?::uuid is null or business_id = ?::uuid) and customer_id = ?
                    order by submitted_at desc
                    """, businessId, businessId, customerId);
        }
        return db.list(db.service(), Feedback.class, """
                select * from feedbacks
                where (?::uuid is null or business_id = ?::uuid) and customer_phone = ?
                order by submitted_at desc
                """, businessId, businessId, customerPhone.trim());
    }
}
