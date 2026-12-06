package com.cxshield.backend.reward;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Repository;

import com.cxshield.backend.supabase.SupabaseDataClient;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

@Repository
public class RewardRepository {

	static final String REWARD_COLUMNS = "id,business_id,name,type,value,quantity_limit,expires_at,conditions,points_cost,"
			+ "created_at,updated_at";

	private static final ParameterizedTypeReference<List<RewardRow>> REWARD_ROWS = new ParameterizedTypeReference<>() {
	};

	private final SupabaseDataClient supabase;

	public RewardRepository(SupabaseDataClient supabase) {
		this.supabase = supabase;
	}

	public List<RewardRow> findByBusiness(String token, UUID businessId) {
		return supabase.select(token, "rewards",
				Map.of("select", REWARD_COLUMNS, "business_id", "eq." + businessId, "order", "created_at.desc"),
				REWARD_ROWS);
	}

	public Optional<RewardRow> insert(String token, Map<String, Object> values) {
		return supabase.insert(token, "rewards", values, REWARD_ROWS).stream().findFirst();
	}

	public Optional<RewardRow> update(String token, UUID businessId, UUID rewardId, Map<String, Object> values) {
		return supabase
			.update(token, "rewards", Map.of("business_id", "eq." + businessId, "id", "eq." + rewardId), values,
					REWARD_ROWS)
			.stream()
			.findFirst();
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record RewardRow(UUID id, @JsonProperty("business_id") UUID businessId, String name, String type, long value,
			@JsonProperty("quantity_limit") Integer quantityLimit, @JsonProperty("expires_at") OffsetDateTime expiresAt,
			String conditions, @JsonProperty("points_cost") Integer pointsCost,
			@JsonProperty("created_at") OffsetDateTime createdAt, @JsonProperty("updated_at") OffsetDateTime updatedAt) {
	}

}
