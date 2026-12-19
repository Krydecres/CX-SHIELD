package com.cxshield.backend.review.social;

import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Repository;

import com.cxshield.backend.db.Db;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

@Repository
public class SocialReviewPostRepository {
    private final Db db;
    public SocialReviewPostRepository(Db db) { this.db = db; }

    public List<PostRow> find(UUID branchId) {
        return db.list(db.service(), PostRow.class,
                "select * from social_review_posts where branch_id = ? order by created_at desc limit 100", branchId);
    }

    public Optional<PostRow> findById(UUID branchId, UUID id) {
        return db.one(db.service(), PostRow.class,
                "select * from social_review_posts where branch_id = ? and id = ?", branchId, id);
    }

    public PostRow insert(UUID businessId, UUID branchId, UUID reviewId, UUID userId,
            String format, String template, String quote, String logoUrl, String svg) {
        Map<String, Object> values = new LinkedHashMap<>();
        values.put("business_id", businessId); values.put("branch_id", branchId);
        values.put("review_id", reviewId); values.put("created_by", userId);
        values.put("format", format); values.put("template", template);
        values.put("quote", quote); values.put("logo_url", logoUrl); values.put("image_svg", svg);
        return db.insertReturning(db.service(), PostRow.class, "social_review_posts", values)
                .orElseThrow(() -> new IllegalStateException("Không lưu được ảnh đánh giá."));
    }

    public boolean delete(UUID branchId, UUID id) {
        return db.update(db.service(), "delete from social_review_posts where branch_id = ? and id = ?", branchId, id) > 0;
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record PostRow(UUID id, @JsonProperty("business_id") UUID businessId,
            @JsonProperty("branch_id") UUID branchId, @JsonProperty("review_id") UUID reviewId,
            @JsonProperty("created_by") UUID createdBy, String format, String template, String quote,
            @JsonProperty("logo_url") String logoUrl, @JsonProperty("image_svg") String imageSvg,
            @JsonProperty("created_at") OffsetDateTime createdAt) {}
}
