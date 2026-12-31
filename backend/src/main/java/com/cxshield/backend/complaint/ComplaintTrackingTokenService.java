package com.cxshield.backend.complaint;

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
public class ComplaintTrackingTokenService {
    private static final long TTL_SECONDS = 365L * 24 * 60 * 60;
    private final JwtService jwtService;
    public ComplaintTrackingTokenService(JwtService jwtService) { this.jwtService = jwtService; }

    public String issue(UUID feedbackId, UUID businessId) {
        Instant now = Instant.now();
        var claims = new JWTClaimsSet.Builder().subject(feedbackId.toString())
                .claim("purpose", "complaint_tracking").claim("business_id", businessId.toString())
                .issueTime(Date.from(now)).expirationTime(Date.from(now.plusSeconds(TTL_SECONDS))).build();
        var jwt = new SignedJWT(new JWSHeader(JWSAlgorithm.HS256), claims);
        try { jwt.sign(new MACSigner(jwtService.getSecretKey())); return jwt.serialize(); }
        catch (JOSEException e) { throw new IllegalStateException("Không thể ký liên kết theo dõi khiếu nại.", e); }
    }

    public TrackingIdentity verify(String token) {
        try {
            var jwt = SignedJWT.parse(token);
            if (!JWSAlgorithm.HS256.equals(jwt.getHeader().getAlgorithm())
                    || !jwt.verify(new MACVerifier(jwtService.getSecretKey()))) throw invalid();
            var claims = jwt.getJWTClaimsSet();
            if (!"complaint_tracking".equals(claims.getStringClaim("purpose"))
                    || claims.getExpirationTime() == null
                    || !claims.getExpirationTime().toInstant().isAfter(Instant.now())) throw invalid();
            return new TrackingIdentity(UUID.fromString(claims.getSubject()),
                    UUID.fromString(claims.getStringClaim("business_id")));
        } catch (ApiException e) { throw e; }
        catch (Exception e) { throw invalid(); }
    }

    private static ApiException invalid() {
        return new ApiException(HttpStatus.UNAUTHORIZED, "COMPLAINT_TRACKING_LINK_INVALID",
                "Liên kết theo dõi đã hết hạn hoặc không hợp lệ.");
    }

    public record TrackingIdentity(UUID feedbackId, UUID businessId) {}
}
