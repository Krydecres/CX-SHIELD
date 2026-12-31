package com.cxshield.backend.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.cxshield.backend.db.Db;
import com.cxshield.backend.entity.FeedbackTopic;
import com.cxshield.backend.entity.FeedbackTopicLink;
import com.cxshield.backend.entity.NfcOrder;
import com.cxshield.backend.entity.PrintDesign;
import com.cxshield.backend.entity.ReviewKeyword;
import com.cxshield.backend.entity.RoutingRule;

import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/** Khi có CSDL thì các repository này phải ghi xuống bảng thật, không giữ trong bộ nhớ (mất khi khởi động lại). */
class PersistedRepositoriesTest {

	private final UUID businessId = UUID.randomUUID();
	private Db db;

	@BeforeEach
	void setUp() {
		db = mock(Db.class);
	}

	@Test
	void routingRuleIsUpsertedByBusiness() {
		new RoutingRuleRepository(db, false).save(new RoutingRule(businessId, 5, 5, true));

		verify(db).upsert(any(), eq("routing_rules"), eq("business_id"), anyMap());
	}

	@Test
	void missingRoutingRuleFallsBackWithoutWriting() {
		when(db.one(any(), eq(RoutingRule.class), anyString(), any())).thenReturn(Optional.empty());

		RoutingRule rule = new RoutingRuleRepository(db, false).findByBusinessId(businessId).orElseThrow();

		assertThat(rule.getSatisfiedMinScore()).isEqualTo(4);
		verify(db, never()).upsert(any(), anyString(), anyString(), anyMap());
	}

	@Test
	void keywordsDesignsAndOrdersAreWrittenToTheirTables() {
		new ReviewKeywordRepository(db, false).save(new ReviewKeyword(null, businessId, "F&B", "Ngon", true));
		new PrintDesignRepository(db, false).save(new PrintDesign());
		new NfcOrderRepository(db, false).save(new NfcOrder());

		verify(db).upsert(any(), eq("review_keywords"), eq("id"), anyMap());
		verify(db).upsert(any(), eq("print_designs"), eq("id"), anyMap());
		verify(db).upsert(any(), eq("nfc_orders"), eq("id"), anyMap());
	}

	@Test
	void listingWithoutBusinessNeverReturnsOtherTenantsData() {
		assertThat(new NfcOrderRepository(db, false).findByBusinessId(null)).isEmpty();
		assertThat(new PrintDesignRepository(db, false).findByBusinessId(null)).isEmpty();
		assertThat(new FeedbackTopicRepository(db, false).findAllActive()).isEmpty();
		verify(db, never()).list(any(), any(), anyString(), any());
	}

	@Test
	void customerTopicIsLinkedOnlyWithinTheSameBusiness() {
		new FeedbackTopicLinkRepository(db, false).save(new FeedbackTopicLink(UUID.randomUUID(), UUID.randomUUID(), null,
				UUID.randomUUID(), "CUSTOMER_SELECT", BigDecimal.ONE, false, Instant.now()));

		verify(db).update(any(), contains("t.business_id = f.business_id"), any(), any(), any(), any(), any());
	}

	@Test
	void smokeModeStillUsesMemory() {
		RoutingRuleRepository repository = new RoutingRuleRepository(db, true);
		repository.save(new RoutingRule(businessId, 3, 5, true));

		assertThat(repository.findByBusinessId(businessId).orElseThrow().getSatisfiedMinScore()).isEqualTo(3);
		verify(db, never()).upsert(any(), anyString(), anyString(), anyMap());
	}

	/** Entity ghi bằng Db.columns: tên thuộc tính JSON phải đúng là tên cột, getter phụ không được lọt vào. */
	@Test
	void entityPropertiesMatchRealColumns() {
		JsonMapper mapper = JsonMapper.builder().build();

		assertThat(columns(mapper, new RoutingRule(businessId, 4, 5, true))).containsExactlyInAnyOrder("id",
				"business_id", "satisfied_min_score", "satisfied_max_score", "public_review_enabled", "created_at",
				"updated_at");
		assertThat(columns(mapper, new ReviewKeyword(null, businessId, "F&B", "Ngon", true)))
			.containsExactlyInAnyOrder("id", "business_id", "industry", "text", "active", "created_at", "updated_at");
		assertThat(columns(mapper, new FeedbackTopic(UUID.randomUUID(), businessId, "Vệ sinh", true)))
			.containsExactlyInAnyOrder("id", "business_id", "name", "is_active", "created_at", "updated_at");
		assertThat(columns(mapper, new PrintDesign())).isSubsetOf("id", "business_id", "qr_code_id", "template",
				"brand_name", "cta_text", "color", "logo_url", "export_format", "size", "file_url", "created_at",
				"updated_at");
		assertThat(columns(mapper, new NfcOrder())).isSubsetOf("id", "business_id", "design_id", "material", "quantity",
				"ship_name", "ship_phone", "ship_address", "status", "created_at", "updated_at");
	}

	private static Set<String> columns(JsonMapper mapper, Object entity) {
		return mapper.convertValue(entity, new TypeReference<Map<String, Object>>() {
		}).keySet();
	}

}
