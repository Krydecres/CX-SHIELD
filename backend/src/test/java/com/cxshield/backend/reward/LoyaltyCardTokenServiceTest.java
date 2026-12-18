package com.cxshield.backend.reward;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.cxshield.backend.security.JwtService;

class LoyaltyCardTokenServiceTest {
    private final LoyaltyCardTokenService tokens = new LoyaltyCardTokenService(
            new JwtService("a-test-jwt-secret-long-enough-for-hmac-sha256", 3600));

    @Test
    void signedCardTokenBindsCustomerAndBusiness() {
        UUID customer = UUID.randomUUID();
        UUID business = UUID.randomUUID();
        var identity = tokens.verify(tokens.issue(customer, business));
        assertThat(identity.customerId()).isEqualTo(customer);
        assertThat(identity.businessId()).isEqualTo(business);
    }

    @Test
    void rejectsInvalidTokens() {
        assertThatThrownBy(() -> tokens.verify("invalid-token"))
                .isInstanceOf(RuntimeException.class);
    }
}
