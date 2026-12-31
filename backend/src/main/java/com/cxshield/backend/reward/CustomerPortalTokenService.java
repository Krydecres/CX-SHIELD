package com.cxshield.backend.reward;

import java.time.Instant;
import java.util.Date;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import com.cxshield.backend.common.ApiException;
import com.cxshield.backend.security.JwtService;
import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jose.crypto.MACVerifier;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;

/** Short lived, signed bearer links for customers who do not create an app account. */
@Service
public class CustomerPortalTokenService {
    private static final long TOKEN_TTL_SECONDS = 365L * 24 * 60 * 60;
    private final JwtService jwtService;

    public CustomerPortalTokenService(JwtService jwtService) { this.jwtService = jwtService; }

    public String issue(UUID customerId, UUID businessId) {
        Instant now = Instant.now();
        var claims = new JWTClaimsSet.Builder().subject(customerId.toString())
                .claim("purpose", "customer_portal").claim("business_id", businessId.toString())
                .issueTime(Date.from(now)).expirationTime(Date.from(now.plusSeconds(TOKEN_TTL_SECONDS))).build();
        var jwt = new SignedJWT(new JWSHeader(JWSAlgorithm.HS256), claims);
        try {
            jwt.sign(new MACSigner(jwtService.getSecretKey()));
            return jwt.serialize();
        } catch (JOSEException e) {
            throw new IllegalStateException("Không thể ký liên kết cá nhân khách hàng.", e);
        }
    }

    public PortalIdentity verify(String token) {
        try {
            var jwt = SignedJWT.parse(token);
            if (!JWSAlgorithm.HS256.equals(jwt.getHeader().getAlgorithm())
                    || !jwt.verify(new MACVerifier(jwtService.getSecretKey()))) throw invalidToken();
            var claims = jwt.getJWTClaimsSet();
            if (!"customer_portal".equals(claims.getStringClaim("purpose"))
                    || claims.getExpirationTime() == null || claims.getExpirationTime().toInstant().isBefore(Instant.now())) {
                throw invalidToken();
            }
            return new PortalIdentity(UUID.fromString(claims.getSubject()), UUID.fromString(claims.getStringClaim("business_id")));
        } catch (ApiException e) {
            throw e;
        } catch (Exception e) {
            throw invalidToken();
        }
    }

    private static ApiException invalidToken() {
        return new ApiException(HttpStatus.UNAUTHORIZED, "CUSTOMER_PORTAL_LINK_INVALID",
                "Liên kết đã hết hạn hoặc không hợp lệ. Hãy mở lại tin nhắn voucher mới nhất.");
    }

    public record PortalIdentity(UUID customerId, UUID businessId) {}
}
