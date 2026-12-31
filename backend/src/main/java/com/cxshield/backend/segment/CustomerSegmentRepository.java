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

    /**
     * Phân nhóm tính trực tiếp từ khảo sát thật, gộp theo số điện thoại trong từng chi nhánh: lần đánh giá gần nhất
     * 4–5 sao là PROMOTERS, 1–3 sao là DETRACTORS. Khách không để lại số (hoặc đã ẩn danh) không vào danh sách.
     * Đặt trước câu {@code select ... from segments}; API ngoài và chăm sóc tự động cũng dùng nguồn này.
     */
    public static final String SEGMENTS = """
            with rated as (
              select s.business_id, s.branch_id, s.customer_id, r.star_rating, f.id as feedback_id,
                     coalesce(r.rated_at, r.created_at) as rated_at,
                     coalesce(nullif(trim(c.full_name), ''), nullif(trim(c.name), '')) as customer_name,
                     regexp_replace(coalesce(nullif(c.phone, ''), nullif(c.phone_number, ''),
                       case when f.consent_at is not null then nullif(f.customer_phone, '') end), '^\\+84', '0') as phone
              from survey_responses r
              join survey_sessions s on s.id = r.session_id
              join customers c on c.id = s.customer_id
              left join feedbacks f on f.response_id = r.id
              where c.anonymized_at is null
            ), segments as (
              select (array_agg(customer_id order by rated_at desc))[1] as id,
                     business_id, branch_id,
                     (array_agg(customer_id order by rated_at desc))[1] as customer_id,
                     (array_agg(customer_name order by rated_at desc) filter (where customer_name is not null))[1]
                       as customer_name,
                     phone as customer_phone,
                     case when (array_agg(star_rating order by rated_at desc))[1] >= 4
                       then 'PROMOTERS' else 'DETRACTORS' end as segment,
                     (array_agg(star_rating order by rated_at desc))[1] as last_rating,
                     count(distinct feedback_id) as complaint_count,
                     max(rated_at) as last_interaction_at
              from rated where phone is not null
              group by business_id, branch_id, phone
            )
            """;

    private final Db db;

    public CustomerSegmentRepository(Db db) {
        this.db = db;
    }

    public List<CustomerSegment> findBySegment(UUID businessId, UUID branchId, CustomerSegmentType segment) {
        return db.list(db.service(), CustomerSegment.class, SEGMENTS + """
                select * from segments
                where (?::uuid is null or business_id = ?::uuid)
                  and (?::uuid is null or branch_id = ?::uuid)
                  and (?::text is null or segment = ?::text)
                order by last_interaction_at desc
                """, businessId, businessId, branchId, branchId,
                segment == null ? null : segment.name(), segment == null ? null : segment.name());
    }

    public Optional<CustomerSegment> findById(UUID id) {
        if (id == null) {
            return Optional.empty();
        }
        return db.one(db.service(), CustomerSegment.class, SEGMENTS + "select * from segments where id = ?", id);
    }

    public List<Feedback> findComplaintsByCustomer(UUID businessId, UUID customerId, String customerPhone) {
        if (customerId == null && (customerPhone == null || customerPhone.isBlank())) {
            return List.of();
        }
        if (customerId != null) {
            return db.list(db.service(), Feedback.class, """
                    select * from feedbacks
                    where (?::uuid is null or business_id = ?::uuid) and (customer_id = ?
                       or regexp_replace(customer_phone, '^\\+84', '0') = regexp_replace(?::text, '^\\+84', '0'))
                    order by submitted_at desc
                    """, businessId, businessId, customerId, customerPhone);
        }
        return db.list(db.service(), Feedback.class, """
                select * from feedbacks
                where (?::uuid is null or business_id = ?::uuid) and customer_phone = ?
                order by submitted_at desc
                """, businessId, businessId, customerPhone.trim());
    }
}
