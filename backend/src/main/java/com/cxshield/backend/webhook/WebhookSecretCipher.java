package com.cxshield.backend.webhook;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Base64;

import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import com.cxshield.backend.common.ApiException;

/**
 * Mã hóa/giải mã secret cho webhook bằng AES-256-GCM.
 * Key được cấu hình qua biến môi trường CXSHIELD_WEBHOOK_ENCRYPTION_KEY (Base64 32 bytes), không hardcode.
 */
@Component
public class WebhookSecretCipher {

	private static final String ALGORITHM = "AES/GCM/NoPadding";
	private static final int IV_LENGTH = 12;
	private static final int TAG_BITS = 128;

	private final SecretKey secretKey;
	private final SecureRandom secureRandom = new SecureRandom();

	public WebhookSecretCipher(@Value("${cxshield.webhook.encryption-key:}") String base64Key) {
		if (base64Key == null || base64Key.isBlank()) {
			this.secretKey = null;
		}
		else {
			byte[] decoded = Base64.getDecoder().decode(base64Key.trim());
			if (decoded.length != 32) {
				throw new IllegalArgumentException("CXSHIELD_WEBHOOK_ENCRYPTION_KEY phải là Base64 của 32 bytes (AES-256).");
			}
			this.secretKey = new SecretKeySpec(decoded, "AES");
		}
	}

	public String encrypt(String plaintext) {
		if (plaintext == null || plaintext.isBlank()) {
			return null;
		}
		if (secretKey == null) {
			throw ApiException.unprocessable("WEBHOOK_ENCRYPTION_NOT_CONFIGURED",
					"Chưa cấu hình CXSHIELD_WEBHOOK_ENCRYPTION_KEY để lưu secret webhook an toàn.");
		}
		try {
			byte[] iv = new byte[IV_LENGTH];
			secureRandom.nextBytes(iv);
			Cipher cipher = Cipher.getInstance(ALGORITHM);
			cipher.init(Cipher.ENCRYPT_MODE, secretKey, new GCMParameterSpec(TAG_BITS, iv));
			byte[] encrypted = cipher.doFinal(plaintext.getBytes(StandardCharsets.UTF_8));
			ByteBuffer buffer = ByteBuffer.allocate(iv.length + encrypted.length);
			buffer.put(iv);
			buffer.put(encrypted);
			return Base64.getEncoder().encodeToString(buffer.array());
		}
		catch (GeneralSecurityException ex) {
			throw new IllegalStateException("Không thể mã hóa secret webhook.", ex);
		}
	}

	public String decrypt(String ciphertext) {
		if (ciphertext == null || ciphertext.isBlank()) {
			return null;
		}
		if (secretKey == null) {
			throw ApiException.unprocessable("WEBHOOK_ENCRYPTION_NOT_CONFIGURED",
					"Chưa cấu hình CXSHIELD_WEBHOOK_ENCRYPTION_KEY để giải mã secret webhook.");
		}
		try {
			byte[] raw = Base64.getDecoder().decode(ciphertext);
			ByteBuffer buffer = ByteBuffer.wrap(raw);
			byte[] iv = new byte[IV_LENGTH];
			buffer.get(iv);
			byte[] encrypted = new byte[buffer.remaining()];
			buffer.get(encrypted);
			Cipher cipher = Cipher.getInstance(ALGORITHM);
			cipher.init(Cipher.DECRYPT_MODE, secretKey, new GCMParameterSpec(TAG_BITS, iv));
			return new String(cipher.doFinal(encrypted), StandardCharsets.UTF_8);
		}
		catch (GeneralSecurityException ex) {
			throw new IllegalStateException("Không thể giải mã secret webhook.", ex);
		}
	}

}
