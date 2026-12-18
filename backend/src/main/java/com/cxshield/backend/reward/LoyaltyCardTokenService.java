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

@Service
public class LoyaltyCardTokenService {
    private final JwtService jwt;
    public LoyaltyCardTokenService(JwtService jwt) { this.jwt = jwt; }

    public String issue(UUID customerId, UUID businessId) {
        Instant now = Instant.now();
        var claims = new JWTClaimsSet.Builder().subject(customerId.toString())
                .claim("purpose", "loyalty_card").claim("business_id", businessId.toString())
                .issueTime(Date.from(now)).expirationTime(Date.from(now.plusSeconds(365L * 24 * 3600))).build();
        var signed = new SignedJWT(new JWSHeader(JWSAlgorithm.HS256), claims);
        try { signed.sign(new MACSigner(jwt.getSecretKey())); return signed.serialize(); }
        catch (JOSEException e) { throw new IllegalStateException("Không thể tạo liên kết thẻ thành viên.", e); }
    }

    public Identity verify(String token) {
        try {
            var signed = SignedJWT.parse(token);
            if (!JWSAlgorithm.HS256.equals(signed.getHeader().getAlgorithm()) || !signed.verify(new MACVerifier(jwt.getSecretKey()))) throw invalid();
            var claims = signed.getJWTClaimsSet();
            if (!"loyalty_card".equals(claims.getStringClaim("purpose")) || claims.getExpirationTime() == null
                    || !claims.getExpirationTime().toInstant().isAfter(Instant.now())) throw invalid();
            return new Identity(UUID.fromString(claims.getSubject()), UUID.fromString(claims.getStringClaim("business_id")));
        } catch (ApiException e) { throw e; }
        catch (Exception e) { throw invalid(); }
    }
    private static ApiException invalid() { return new ApiException(HttpStatus.UNAUTHORIZED, "LOYALTY_CARD_LINK_INVALID", "Liên kết thẻ thành viên hết hạn hoặc không hợp lệ."); }
    public record Identity(UUID customerId, UUID businessId) {}
}
