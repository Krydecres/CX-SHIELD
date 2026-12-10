package com.cxshield.backend.brand;

import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Repository;

import com.cxshield.backend.supabase.SupabaseAdminClient;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Truy cập bảng public.brand_settings qua Supabase Admin Client.
 */
@Repository
public class BrandSettingsRepository {

	private static final ParameterizedTypeReference<List<BrandSettingsRow>> BRAND_ROWS = new ParameterizedTypeReference<>() {
	};

	private final SupabaseAdminClient supabaseAdmin;

	public BrandSettingsRepository(SupabaseAdminClient supabaseAdmin) {
		this.supabaseAdmin = supabaseAdmin;
	}

	public Optional<BrandSettingsRow> findByBusinessId(UUID businessId) {
		// Smoke test chạy với Supabase giả; không gọi mạng, để luồng QR dùng giá trị mặc định.
		if (supabaseAdmin == null || !supabaseAdmin.isEnabled()) {
			return Optional.empty();
		}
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

		Optional<BrandSettingsRow> existing = findByBusinessId(businessId);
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
