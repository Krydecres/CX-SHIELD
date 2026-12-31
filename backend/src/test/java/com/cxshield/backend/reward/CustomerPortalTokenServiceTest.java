package com.cxshield.backend.reward;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.cxshield.backend.security.JwtService;

class CustomerPortalTokenServiceTest {
    private final CustomerPortalTokenService service = new CustomerPortalTokenService(new JwtService(
            "test-secret-that-is-at-least-32-bytes-long-for-hmac", 3600));

    @Test void signedLinkResolvesOnlyItsCustomerAndBusiness() {
        UUID customer = UUID.randomUUID(), business = UUID.randomUUID();
        var identity = service.verify(service.issue(customer, business));
        assertThat(identity.customerId()).isEqualTo(customer);
        assertThat(identity.businessId()).isEqualTo(business);
    }

    @Test void rejectsModifiedLink() {
        String token = service.issue(UUID.randomUUID(), UUID.randomUUID());
        int signatureStart = token.lastIndexOf('.') + 1;
        char changed = token.charAt(signatureStart) == 'A' ? 'B' : 'A';
        String tampered = token.substring(0, signatureStart) + changed + token.substring(signatureStart + 1);
        assertThatThrownBy(() -> service.verify(tampered))
                .hasMessageContaining("Liên kết đã hết hạn");
    }
}
