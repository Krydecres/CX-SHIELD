package com.cxshield.backend.review.social;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.cxshield.backend.account.AccountRepository;
import com.cxshield.backend.account.AccountRepository.BranchRow;
import com.cxshield.backend.account.AccountRepository.MembershipRow;
import com.cxshield.backend.account.AccountRepository.RoleRef;
import com.cxshield.backend.config.SmokeTestMode;
import com.cxshield.backend.common.ApiException;
import com.cxshield.backend.mobile.ReviewInboxRepository;
import com.cxshield.backend.mobile.ReviewInboxRepository.ReviewRow;

class SocialReviewPostServiceTest {
    private final AccountRepository accounts = mock(AccountRepository.class);
    private final ReviewInboxRepository reviews = new ReviewInboxRepository(null, (SmokeTestMode) null);
    private final SocialReviewPostRepository posts = mock(SocialReviewPostRepository.class);
    private final UUID branch = UUID.randomUUID(), business = UUID.randomUUID(), user = UUID.randomUUID();
    private final String token = "jwt";
    private SocialReviewPostService service;

    @BeforeEach void setUp() {
        service = new SocialReviewPostService(accounts, reviews, posts);
        when(accounts.findBranch(token, branch)).thenReturn(Optional.of(new BranchRow(branch, business, "A", "Test", null, null, "ACTIVE", null)));
        when(accounts.findActiveMemberships(token, user)).thenReturn(List.of(new MembershipRow(UUID.randomUUID(), business, "ACTIVE", new RoleRef("OWNER"), null)));
    }

    @Test void createsPostFromOwnedFiveStarReview() {
        UUID reviewId = UUID.randomUUID();
        reviews.insertReviewIfAbsent(business, "review-1", new ReviewRow(reviewId, branch, "Lan", 5, "Rất tốt", OffsetDateTime.now(), "PENDING", null, "review-1"));
        var saved = new SocialReviewPostRepository.PostRow(UUID.randomUUID(), business, branch, reviewId, user,
                "SQUARE", "CLASSIC", "Rất tốt", null, "<svg width=\"1080\"></svg>", OffsetDateTime.now());
        when(posts.insert(eq(business), eq(branch), eq(reviewId), eq(user), eq("SQUARE"), eq("CLASSIC"),
                eq("Rất tốt"), eq(null), any())).thenReturn(saved);

        var result = service.create(token, user, branch,
                new SocialReviewPostService.CreateRequest(reviewId, "SQUARE", "CLASSIC", "Rất tốt", null, saved.imageSvg()));

        assertThat(result.id()).isEqualTo(saved.id());
        verify(posts).insert(eq(business), eq(branch), eq(reviewId), eq(user), eq("SQUARE"), eq("CLASSIC"),
                eq("Rất tốt"), eq(null), eq(saved.imageSvg()));
    }

    @Test void rejectsFourStarReviewAndUnsafeSvg() {
        UUID reviewId = UUID.randomUUID();
        reviews.insertReviewIfAbsent(business, "review-2", new ReviewRow(reviewId, branch, "Lan", 4, "Tốt", OffsetDateTime.now(), "PENDING", null, "review-2"));
        var request = new SocialReviewPostService.CreateRequest(reviewId, "SQUARE", "CLASSIC", "Tốt", null, "<svg></svg>");
        assertThatThrownBy(() -> service.create(token, user, branch, request)).isInstanceOf(ApiException.class);

        UUID fiveStar = UUID.randomUUID();
        reviews.insertReviewIfAbsent(business, "review-3", new ReviewRow(fiveStar, branch, "Lan", 5, "Tốt", OffsetDateTime.now(), "PENDING", null, "review-3"));
        var unsafe = new SocialReviewPostService.CreateRequest(fiveStar, "SQUARE", "CLASSIC", "Tốt", null, "<svg><script>alert(1)</script></svg>");
        assertThatThrownBy(() -> service.create(token, user, branch, unsafe)).isInstanceOf(ApiException.class)
                .hasMessageContaining("SVG không hợp lệ");
    }
}
