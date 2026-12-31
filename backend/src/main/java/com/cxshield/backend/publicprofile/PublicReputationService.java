package com.cxshield.backend.publicprofile;

import java.math.BigDecimal;
import java.util.List;
import java.net.URI;
import java.util.regex.Pattern;

import org.springframework.stereotype.Service;

import com.cxshield.backend.common.ApiException;

@Service
public class PublicReputationService {
    private static final Pattern SLUG = Pattern.compile("^[a-z0-9][a-z0-9-]{1,79}$");
    private final PublicReputationRepository repository;
    public PublicReputationService(PublicReputationRepository repository) { this.repository = repository; }

    public PublicReputationProfile get(String rawSlug) {
        String slug = rawSlug == null ? "" : rawSlug.trim().toLowerCase(java.util.Locale.ROOT);
        if (!SLUG.matcher(slug).matches()) throw ApiException.badRequest("INVALID_PUBLIC_SLUG", "Đường dẫn hồ sơ không hợp lệ.");
        var business = repository.findBusiness(slug)
                .orElseThrow(() -> ApiException.notFound("PUBLIC_PROFILE_NOT_FOUND", "Không tìm thấy hồ sơ uy tín công khai."));
        var rating = repository.rating(business.id());
        return new PublicReputationProfile(business.publicSlug(), business.brandName(), business.displayName(),
                business.industry(), business.logoUrl(), safeColor(business.primaryColor()),
                rating.averageRating() == null ? BigDecimal.ZERO : rating.averageRating(), rating.reviewCount(),
                verifiedGoogleUrl(repository.googleReviewUrl(business.id())), repository.testimonials(business.id()),
                repository.sharedPosts(business.id()));
    }

    private String verifiedGoogleUrl(String value) {
        if (value == null || value.isBlank()) return null;
        try {
            URI uri = URI.create(value.trim());
            String host = uri.getHost();
            if ("https".equalsIgnoreCase(uri.getScheme()) && host != null) {
                host = host.toLowerCase(java.util.Locale.ROOT);
                if (host.equals("google.com") || host.endsWith(".google.com")
                        || host.equals("goo.gl") || host.endsWith(".goo.gl")
                        || host.equals("g.page") || host.endsWith(".g.page")) return uri.toString();
            }
        } catch (IllegalArgumentException ignored) { }
        return null;
    }

    private String safeColor(String color) {
        return color != null && color.matches("^#[0-9a-fA-F]{6}$") ? color : "#1E40AF";
    }

    public record PublicReputationProfile(String slug, String brandName, String displayName, String industry,
            String logoUrl, String primaryColor, BigDecimal averageRating, long reviewCount,
            String googleReviewUrl, List<PublicReputationRepository.TestimonialRow> testimonials,
            List<PublicReputationRepository.SharedPostRow> socialPosts) {}
}
