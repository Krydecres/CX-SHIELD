package com.cxshield.backend.brand;

import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Repository;

import com.cxshield.backend.config.SmokeTestMode;
import com.cxshield.backend.db.DatabaseException;
import com.cxshield.backend.db.Db;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Truy cập bảng public.brand_settings bằng JDBC (vai trò service_role).
 */
@Repository
public class BrandSettingsRepository {

	private static final Logger log = LoggerFactory.getLogger(BrandSettingsRepository.class);

	private final Db db;
	private final SmokeTestMode smokeTestMode;

	public BrandSettingsRepository(Db db) {
		this(db, null);
	}

	@Autowired
	public BrandSettingsRepository(Db db, @Autowired(required = false) SmokeTestMode smokeTestMode) {
		this.db = db;
		this.smokeTestMode = smokeTestMode;
	}

	public Optional<BrandSettingsRow> findByBusinessId(UUID businessId) {
		// Smoke test không có CSDL; không gọi mạng, để luồng QR dùng giá trị mặc định.
		if ((smokeTestMode != null && smokeTestMode.isEnabled()) || db == null || !db.isEnabled()) {
			return Optional.empty();
		}
		try {
			return selectByBusinessId(businessId);
		}
		catch (DatabaseException ex) {
			log.warn("Không thể đọc brand_settings cho cơ sở {}, dùng cấu hình mặc định: {}", businessId,
					ex.getMessage());
			return Optional.empty();
		}
	}

	private Optional<BrandSettingsRow> selectByBusinessId(UUID businessId) {
		return db.one(db.service(), BrandSettingsRow.class, """
				select id, business_id, logo_url, primary_color, thank_you_message
				from brand_settings where business_id = ? limit 1
				""", businessId);
	}

	public BrandSettingsRow upsert(UUID businessId, String logoUrl, String primaryColor, String thankYouMessage) {
		Map<String, Object> body = new LinkedHashMap<>();
		body.put("business_id", businessId);
		body.put("logo_url", logoUrl);
		body.put("primary_color", primaryColor);
		body.put("thank_you_message", thankYouMessage);
		body.put("updated_at", OffsetDateTime.now().toString());

		Optional<BrandSettingsRow> existing = selectByBusinessId(businessId);
		if (existing.isPresent()) {
			db.updateColumns(db.service(), "brand_settings", body, "business_id = ?", businessId);
			return new BrandSettingsRow(existing.get().id(), businessId, logoUrl, primaryColor, thankYouMessage);
		}
		return db.insertReturning(db.service(), BrandSettingsRow.class, "brand_settings", body).orElseThrow();
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record BrandSettingsRow(UUID id, @JsonProperty("business_id") UUID businessId,
			@JsonProperty("logo_url") String logoUrl, @JsonProperty("primary_color") String primaryColor,
			@JsonProperty("thank_you_message") String thankYouMessage) {
	}

}
