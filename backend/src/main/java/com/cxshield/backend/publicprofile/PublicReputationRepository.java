package com.cxshield.backend.publicprofile;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Repository;

import com.cxshield.backend.db.Db;
import com.fasterxml.jackson.annotation.JsonProperty;

@Repository
public class PublicReputationRepository {
    private final Db db;
    public PublicReputationRepository(Db db) { this.db = db; }

    public Optional<BusinessProfileRow> findBusiness(String slug) {
        return db.one(db.service(), BusinessProfileRow.class, """
                select id, public_slug, brand_name, display_name, industry, logo_url, primary_color
                from businesses where lower(public_slug) = lower(?) and status = 'ACTIVE'
                """, slug);
    }

    public RatingRow rating(UUID businessId) {
        return db.one(db.service(), RatingRow.class, """
                select count(*) as review_count, coalesce(avg(r.rating), 0)::numeric(3,2) as average_rating
                from google_reviews r join branches b on b.id = r.branch_id
                where b.business_id = ? and b.deleted_at is null
                """, businessId).orElse(new RatingRow(0, BigDecimal.ZERO));
    }

    public String googleReviewUrl(UUID businessId) {
        return db.one(db.service(), GoogleUrlRow.class, """
                select p.review_direct_url from review_platforms p
                join branches b on b.id = p.branch_id
                where b.business_id = ? and p.is_active = true
                  and lower(p.platform_name) like '%google%'
                  and p.review_direct_url is not null and p.review_direct_url <> ''
                order by p.routing_weight_percent desc nulls last, p.updated_at desc nulls last
                limit 1
                """, businessId).map(GoogleUrlRow::reviewDirectUrl).orElse(null);
    }

    public List<TestimonialRow> testimonials(UUID businessId) {
        return db.list(db.service(), TestimonialRow.class, """
                select r.id, coalesce(r.reviewer_name, r.author, 'Khách hàng') as author,
                       coalesce(r.comment, r.content, '') as quote, r.rating, r.review_time
                from google_reviews r join branches b on b.id = r.branch_id
                where b.business_id = ? and b.deleted_at is null and r.rating >= 4
                  and coalesce(r.comment, r.content, '') <> ''
                order by r.rating desc, r.review_time desc nulls last
                limit 8
                """, businessId);
    }

    public List<SharedPostRow> sharedPosts(UUID businessId) {
        return db.list(db.service(), SharedPostRow.class, """
                select p.id, p.quote, p.format, p.template, coalesce(r.reviewer_name, r.author, 'Khách hàng') as author,
                       p.created_at
                from social_review_posts p
                left join google_reviews r on r.id = p.review_id
                where p.business_id = ?
                order by p.created_at desc limit 6
                """, businessId);
    }

    public record BusinessProfileRow(UUID id, @JsonProperty("public_slug") String publicSlug,
            @JsonProperty("brand_name") String brandName, @JsonProperty("display_name") String displayName,
            String industry, @JsonProperty("logo_url") String logoUrl,
            @JsonProperty("primary_color") String primaryColor) {}
    public record RatingRow(@JsonProperty("review_count") long reviewCount,
            @JsonProperty("average_rating") BigDecimal averageRating) {}
    public record GoogleUrlRow(@JsonProperty("review_direct_url") String reviewDirectUrl) {}
    public record TestimonialRow(UUID id, String author, String quote, int rating,
            @JsonProperty("review_time") OffsetDateTime reviewTime) {}
    public record SharedPostRow(UUID id, String quote, String format, String template, String author,
            @JsonProperty("created_at") OffsetDateTime createdAt) {}
}
