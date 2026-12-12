package com.cxshield.backend.security;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;

@Service
public class JwtService {

	private static final long DEFAULT_EXPIRATION_SECONDS = 86400; // 24 hours

	private final SecretKey secretKey;
	private final long expirationSeconds;

	public JwtService(
			@Value("${JWT_SECRET:cxshield-local-dev-jwt-secret-key-please-change-in-production-32bytes}") String secret,
			@Value("${JWT_EXPIRATION_SECONDS:86400}") long expirationSeconds) {
		byte[] keyBytes = secret.getBytes(StandardCharsets.UTF_8);
		this.secretKey = new SecretKeySpec(keyBytes, "HmacSHA256");
		this.expirationSeconds = expirationSeconds > 0 ? expirationSeconds : DEFAULT_EXPIRATION_SECONDS;
	}

	public SecretKey getSecretKey() {
		return secretKey;
	}

	public String generateToken(AppUser user) {
		Instant now = Instant.now();
		JWTClaimsSet claims = new JWTClaimsSet.Builder()
				.subject(user.id().toString())
				.claim("email", user.email())
				.claim("role", "authenticated")
				.issueTime(Date.from(now))
				.expirationTime(Date.from(now.plusSeconds(expirationSeconds)))
				.build();

		SignedJWT signedJWT = new SignedJWT(new JWSHeader(JWSAlgorithm.HS256), claims);
		try {
			signedJWT.sign(new MACSigner(secretKey));
			return signedJWT.serialize();
		} catch (JOSEException e) {
			throw new IllegalStateException("Failed to sign JWT", e);
		}
	}
}

