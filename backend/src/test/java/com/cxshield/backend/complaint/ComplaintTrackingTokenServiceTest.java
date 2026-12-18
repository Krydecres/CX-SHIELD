package com.cxshield.backend.complaint;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.cxshield.backend.security.JwtService;

class ComplaintTrackingTokenServiceTest {
    private final ComplaintTrackingTokenService service = new ComplaintTrackingTokenService(
            new JwtService("test-secret-that-is-long-enough-for-hmac-sha256", 3600));

    @Test
    void signedLinkIsBoundToComplaintAndBusiness() {
        UUID feedbackId = UUID.randomUUID();
        UUID businessId = UUID.randomUUID();

        var identity = service.verify(service.issue(feedbackId, businessId));

        assertThat(identity.feedbackId()).isEqualTo(feedbackId);
        assertThat(identity.businessId()).isEqualTo(businessId);
    }

    @Test
    void rejectsMalformedOrTamperedLinks() {
        String token = service.issue(UUID.randomUUID(), UUID.randomUUID());
        String tampered = token.substring(0, token.length() - 2) + "xx";

        assertThatThrownBy(() -> service.verify("not-a-jwt"))
                .isInstanceOf(RuntimeException.class);
        assertThatThrownBy(() -> service.verify(tampered))
                .isInstanceOf(RuntimeException.class);
    }
}
