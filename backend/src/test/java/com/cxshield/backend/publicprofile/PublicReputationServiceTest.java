package com.cxshield.backend.publicprofile;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.cxshield.backend.common.ApiException;

class PublicReputationServiceTest {
    private final PublicReputationRepository repository = mock(PublicReputationRepository.class);
    private final PublicReputationService service = new PublicReputationService(repository);

    @Test void returnsPublicReputationAndVerifiedGoogleLink() {
        UUID id = UUID.randomUUID();
        when(repository.findBusiness("maison-coffee")).thenReturn(Optional.of(new PublicReputationRepository.BusinessProfileRow(
                id, "maison-coffee", "Maison Coffee", "Maison Coffee", "Cafe", null, "#123456")));
        when(repository.rating(id)).thenReturn(new PublicReputationRepository.RatingRow(16, new BigDecimal("4.75")));
        when(repository.googleReviewUrl(id)).thenReturn("https://maps.google.com/?cid=123");
        when(repository.testimonials(id)).thenReturn(List.of());
        when(repository.sharedPosts(id)).thenReturn(List.of());

        var profile = service.get("Maison-Coffee");

        assertThat(profile.slug()).isEqualTo("maison-coffee");
        assertThat(profile.averageRating()).isEqualByComparingTo("4.75");
        assertThat(profile.reviewCount()).isEqualTo(16);
        assertThat(profile.googleReviewUrl()).startsWith("https://maps.google.com/");
    }

    @Test void rejectsInvalidAndUnknownSlugs() {
        assertThatThrownBy(() -> service.get("../../businesses")).isInstanceOf(ApiException.class)
                .hasMessageContaining("không hợp lệ");
        when(repository.findBusiness("unknown-place")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.get("unknown-place")).isInstanceOf(ApiException.class)
                .hasMessageContaining("Không tìm thấy");
    }

    @Test void suppressesUnverifiedGoogleLinkHosts() {
        UUID id = UUID.randomUUID();
        when(repository.findBusiness("test-place")).thenReturn(Optional.of(new PublicReputationRepository.BusinessProfileRow(
                id, "test-place", "Test", "Test", null, null, null)));
        when(repository.rating(id)).thenReturn(new PublicReputationRepository.RatingRow(0, BigDecimal.ZERO));
        when(repository.googleReviewUrl(id)).thenReturn("https://attacker.example/reviews");
        when(repository.testimonials(id)).thenReturn(List.of());
        when(repository.sharedPosts(id)).thenReturn(List.of());

        assertThat(service.get("test-place").googleReviewUrl()).isNull();
    }
}
