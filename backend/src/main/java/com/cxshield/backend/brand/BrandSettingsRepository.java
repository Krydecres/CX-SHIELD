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
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Repository;

import com.cxshield.backend.config.SmokeTestMode;
import com.cxshield.backend.supabase.SupabaseAdminClient;
import com.cxshield.backend.supabase.SupabaseException;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Truy cập bảng public.brand_settings qua Supabase Admin Client.
 */
@Repository
public class BrandSettingsRepository {

	private static final Logger log = LoggerFactory.getLogger(BrandSettingsRepository.class);

	private static final ParameterizedTypeReference<List<BrandSettingsRow>> BRAND_ROWS = new ParameterizedTypeReference<>() {
	};

	private final SupabaseAdminClient supabaseAdmin;
	private final SmokeTestMode smokeTestMode;

	public BrandSettingsRepository(SupabaseAdminClient supabaseAdmin) {
		this(supabaseAdmin, null);
	}

	@Autowired
	public BrandSettingsRepository(SupabaseAdminClient supabaseAdmin,
			@Autowired(required = false) SmokeTestMode smokeTestMode) {
		this.supabaseAdmin = supabaseAdmin;
		this.smokeTestMode = smokeTestMode;
	}

	public Optional<BrandSettingsRow> findByBusinessId(UUID businessId) {
		// Smoke test chạy với Supabase giả; không gọi mạng, để luồng QR dùng giá trị mặc định.
		if ((smokeTestMode != null && smokeTestMode.isEnabled())
				|| supabaseAdmin == null || !supabaseAdmin.isEnabled()) {
			return Optional.empty();
		}
		try {
			return selectByBusinessId(businessId);
		}
		catch (SupabaseException ex) {
			log.warn("Không thể đọc brand_settings cho cơ sở {}, dùng cấu hình mặc định: {}", businessId,
					ex.getMessage());
			return Optional.empty();
		}
	}

	private Optional<BrandSettingsRow> selectByBusinessId(UUID businessId) {
		return supabaseAdmin
			.select("brand_settings",
					Map.of("select", "id,business_id,logo_url,primary_color,thank_you_message", "business_id",
							"eq." + businessId),
					BRAND_ROWS)
			.stream()
			.findFirst();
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
			supabaseAdmin.update("brand_settings", Map.of("business_id", "eq." + businessId), body);
			return new BrandSettingsRow(existing.get().id(), businessId, logoUrl, primaryColor, thankYouMessage);
		}
		return supabaseAdmin.insert("brand_settings", body, BRAND_ROWS).getFirst();
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record BrandSettingsRow(UUID id, @JsonProperty("business_id") UUID businessId,
			@JsonProperty("logo_url") String logoUrl, @JsonProperty("primary_color") String primaryColor,
			@JsonProperty("thank_you_message") String thankYouMessage) {
	}

}
