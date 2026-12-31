package com.cxshield.backend.abtest;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Repository;

import com.cxshield.backend.config.SmokeTestMode;
import com.cxshield.backend.db.DatabaseException;
import com.cxshield.backend.db.Db;
import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/**
 * SCRUM-490 (E34.3 / D6-09): Kho dữ liệu ab_tests và ab_test_variants.
 * Hỗ trợ fallback in-memory trong chế độ SmokeTestMode / unit test.
 */
@Repository
public class AbTestRepository {

	private final Db db;
	private final boolean smokeMode;

	private final Map<UUID, TestRow> testStore = new ConcurrentHashMap<>();
	private final Map<UUID, Map<String, VariantRow>> variantStore = new ConcurrentHashMap<>();

	public AbTestRepository() {
		this(null, true);
	}

	@Autowired
	public AbTestRepository(Db db, @Autowired(required = false) SmokeTestMode smokeTestMode) {
		this(db, smokeTestMode != null && smokeTestMode.isEnabled());
	}

	AbTestRepository(Db db, boolean smokeMode) {
		this.db = db;
		this.smokeMode = smokeMode || db == null || !db.isEnabled();
	}

	public List<TestRow> findTestsByBusiness(UUID businessId) {
		if (businessId == null) {
			return List.of();
		}
		if (smokeMode) {
			ensureDefaultSmokeTest(businessId);
			return testStore.values().stream()
					.filter(t -> businessId.equals(t.businessId()))
					.sorted(Comparator.comparing(TestRow::createdAt, Comparator.nullsLast(Comparator.reverseOrder())))
					.toList();
		}
		try {
			return db.list(db.service(), TestRow.class, """
					select id, business_id, branch_id, name, status, winner_variant_key,
					       created_by, created_at, updated_at, concluded_at
					from ab_tests
					where business_id = ?
					order by created_at desc
					""", businessId);
		} catch (DatabaseException ex) {
			return List.of();
		}
	}

	public Optional<TestRow> findTestById(UUID testId) {
		if (testId == null) {
			return Optional.empty();
		}
		if (smokeMode) {
			return Optional.ofNullable(testStore.get(testId));
		}
		try {
			return db.one(db.service(), TestRow.class, """
					select id, business_id, branch_id, name, status, winner_variant_key,
					       created_by, created_at, updated_at, concluded_at
					from ab_tests
					where id = ?
					limit 1
					""", testId);
		} catch (DatabaseException ex) {
			return Optional.empty();
		}
	}

	public List<VariantRow> findVariantsByTest(UUID testId) {
		if (testId == null) {
			return List.of();
		}
		if (smokeMode) {
			Map<String, VariantRow> m = variantStore.get(testId);
			if (m == null) {
				return List.of();
			}
			return m.values().stream()
					.sorted(Comparator.comparing(VariantRow::variantKey))
					.toList();
		}
		try {
			return db.list(db.service(), VariantRow.class, """
					select id, test_id, variant_key, traffic_weight, headline_text, cta_text,
					       banner_image_url, button_position, impressions, survey_completions, google_clicks
					from ab_test_variants
					where test_id = ?
					order by variant_key asc
					""", testId);
		} catch (DatabaseException ex) {
			return List.of();
		}
	}

	public TestRow saveTestWithVariants(TestRow test, VariantRow varA, VariantRow varB, boolean isNew) {
		Instant now = Instant.now();
		UUID testId = test.id() != null ? test.id() : UUID.randomUUID();
		TestRow existing = testStore.get(testId);

		TestRow savedTest = new TestRow(
				testId,
				test.businessId(),
				test.branchId(),
				test.name(),
				test.status(),
				test.winnerVariantKey(),
				test.createdBy(),
				isNew ? now : (existing != null ? existing.createdAt() : test.createdAt()),
				now,
				test.concludedAt());

		Map<String, VariantRow> prevVars = variantStore.getOrDefault(testId, Map.of());
		VariantRow prevA = prevVars.get("A");
		VariantRow prevB = prevVars.get("B");

		VariantRow savedA = new VariantRow(
				prevA != null ? prevA.id() : (varA.id() != null ? varA.id() : UUID.randomUUID()),
				testId,
				"A",
				varA.trafficWeight(),
				varA.headlineText(),
				varA.ctaText(),
				varA.bannerImageUrl(),
				varA.buttonPosition(),
				prevA != null ? prevA.impressions() : varA.impressions(),
				prevA != null ? prevA.surveyCompletions() : varA.surveyCompletions(),
				prevA != null ? prevA.googleClicks() : varA.googleClicks());

		VariantRow savedB = new VariantRow(
				prevB != null ? prevB.id() : (varB.id() != null ? varB.id() : UUID.randomUUID()),
				testId,
				"B",
				varB.trafficWeight(),
				varB.headlineText(),
				varB.ctaText(),
				varB.bannerImageUrl(),
				varB.buttonPosition(),
				prevB != null ? prevB.impressions() : varB.impressions(),
				prevB != null ? prevB.surveyCompletions() : varB.surveyCompletions(),
				prevB != null ? prevB.googleClicks() : varB.googleClicks());

		if (smokeMode) {
			testStore.put(testId, savedTest);
			Map<String, VariantRow> m = new ConcurrentHashMap<>();
			m.put("A", savedA);
			m.put("B", savedB);
			variantStore.put(testId, m);
			return savedTest;
		}

		if (isNew) {
			db.update(db.service(), """
					insert into ab_tests (
					    id, business_id, branch_id, name, status, winner_variant_key,
					    created_by, created_at, updated_at, concluded_at
					) values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
					""",
					savedTest.id(), savedTest.businessId(), savedTest.branchId(), savedTest.name(),
					savedTest.status(), savedTest.winnerVariantKey(), savedTest.createdBy(),
					savedTest.createdAt(), savedTest.updatedAt(), savedTest.concludedAt());
		} else {
			db.update(db.service(), """
					update ab_tests
					set branch_id = ?, name = ?, status = ?, winner_variant_key = ?,
					    updated_at = ?, concluded_at = ?
					where id = ? and business_id = ?
					""",
					savedTest.branchId(), savedTest.name(), savedTest.status(),
					savedTest.winnerVariantKey(), savedTest.updatedAt(), savedTest.concludedAt(),
					savedTest.id(), savedTest.businessId());
		}

		for (VariantRow v : List.of(savedA, savedB)) {
			db.update(db.service(), """
					insert into ab_test_variants (
					    id, test_id, variant_key, traffic_weight, headline_text, cta_text,
					    banner_image_url, button_position, impressions, survey_completions, google_clicks
					) values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
					on conflict (test_id, variant_key) do update
					set traffic_weight = excluded.traffic_weight,
					    headline_text = excluded.headline_text,
					    cta_text = excluded.cta_text,
					    banner_image_url = excluded.banner_image_url,
					    button_position = excluded.button_position
					""",
					v.id(), testId, v.variantKey(), v.trafficWeight(), v.headlineText(),
					v.ctaText(), v.bannerImageUrl(), v.buttonPosition(),
					v.impressions(), v.surveyCompletions(), v.googleClicks());
		}
		return findTestById(testId).orElse(savedTest);
	}

	public Optional<TestRow> markWinner(UUID businessId, UUID testId, String winnerKey) {
		Instant now = Instant.now();
		if (smokeMode) {
			TestRow existing = testStore.get(testId);
			if (existing == null || !businessId.equals(existing.businessId())) {
				return Optional.empty();
			}
			TestRow updated = new TestRow(
					existing.id(),
					existing.businessId(),
					existing.branchId(),
					existing.name(),
					AbTestDtos.STATUS_CONCLUDED,
					winnerKey,
					existing.createdBy(),
					existing.createdAt(),
					now,
					now);
			testStore.put(testId, updated);
			return Optional.of(updated);
		}
		return db.one(db.service(), TestRow.class, """
				update ab_tests
				set status = 'CONCLUDED',
				    winner_variant_key = ?,
				    concluded_at = ?,
				    updated_at = ?
				where id = ? and business_id = ?
				returning id, business_id, branch_id, name, status, winner_variant_key,
				          created_by, created_at, updated_at, concluded_at
				""", winnerKey, now, now, testId, businessId);
	}

	public boolean deleteTest(UUID businessId, UUID testId) {
		if (businessId == null || testId == null) {
			return false;
		}
		if (smokeMode) {
			TestRow existing = testStore.get(testId);
			if (existing == null || !businessId.equals(existing.businessId())) {
				return false;
			}
			testStore.remove(testId);
			variantStore.remove(testId);
			return true;
		}
		int deleted = db.update(db.service(),
				"delete from ab_tests where id = ? and business_id = ?",
				testId, businessId);
		return deleted > 0;
	}

	public Optional<VariantRow> incrementMetric(UUID variantId, String metricColumn) {
		if (variantId == null) {
			return Optional.empty();
		}
		if (smokeMode) {
			for (Map<String, VariantRow> vars : variantStore.values()) {
				for (Map.Entry<String, VariantRow> entry : vars.entrySet()) {
					VariantRow v = entry.getValue();
					if (variantId.equals(v.id())) {
						VariantRow next = new VariantRow(
								v.id(),
								v.testId(),
								v.variantKey(),
								v.trafficWeight(),
								v.headlineText(),
								v.ctaText(),
								v.bannerImageUrl(),
								v.buttonPosition(),
								"impressions".equals(metricColumn) ? v.impressions() + 1 : v.impressions(),
								"survey_completions".equals(metricColumn) ? v.surveyCompletions() + 1 : v.surveyCompletions(),
								"google_clicks".equals(metricColumn) ? v.googleClicks() + 1 : v.googleClicks());
						vars.put(entry.getKey(), next);
						return Optional.of(next);
					}
				}
			}
			return Optional.empty();
		}
		String sql = switch (metricColumn) {
			case "impressions" -> "update ab_test_variants set impressions = impressions + 1 where id = ? returning *";
			case "survey_completions" ->
					"update ab_test_variants set survey_completions = survey_completions + 1 where id = ? returning *";
			case "google_clicks" ->
					"update ab_test_variants set google_clicks = google_clicks + 1 where id = ? returning *";
			default -> throw new IllegalArgumentException("Unsupported metric: " + metricColumn);
		};
		return db.one(db.service(), VariantRow.class, sql, variantId);
	}

	private void ensureDefaultSmokeTest(UUID businessId) {
		boolean exists = testStore.values().stream().anyMatch(t -> businessId.equals(t.businessId()));
		if (exists) {
			return;
		}
		Instant now = Instant.now();
		UUID testId = UUID.nameUUIDFromBytes((businessId + ":ab1").getBytes());
		TestRow test = new TestRow(
				testId,
				businessId,
				null,
				"Thử nghiệm lời mời nhận voucher vs lời mời chân thành",
				AbTestDtos.STATUS_RUNNING,
				null,
				null,
				now.minus(7, ChronoUnit.DAYS),
				now,
				null);
		VariantRow varA = new VariantRow(
				UUID.nameUUIDFromBytes((testId + ":A").getBytes()),
				testId,
				"A",
				50,
				"Chia sẻ cảm nhận trong 15 giây để giúp quán phục vụ tốt hơn!",
				"Đánh giá trên Google ngay",
				null,
				AbTestDtos.POS_BOTTOM,
				200,
				120,
				48);
		VariantRow varB = new VariantRow(
				UUID.nameUUIDFromBytes((testId + ":B").getBytes()),
				testId,
				"B",
				50,
				"Đánh giá 15 giây — Nhận ngay Voucher giảm 20% cho lần ghé sau!",
				"Nhận quà & Đánh giá Google",
				"https://images.cxshield.local/promo-gift.png",
				AbTestDtos.POS_STICKY_BOTTOM,
				200,
				156,
				74);
		testStore.put(testId, test);
		Map<String, VariantRow> m = new ConcurrentHashMap<>();
		m.put("A", varA);
		m.put("B", varB);
		variantStore.put(testId, m);
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record TestRow(
			UUID id,
			@JsonAlias("business_id") UUID businessId,
			@JsonAlias("branch_id") UUID branchId,
			String name,
			String status,
			@JsonAlias("winner_variant_key") String winnerVariantKey,
			@JsonAlias("created_by") UUID createdBy,
			@JsonAlias("created_at") Instant createdAt,
			@JsonAlias("updated_at") Instant updatedAt,
			@JsonAlias("concluded_at") Instant concludedAt) {
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record VariantRow(
			UUID id,
			@JsonAlias("test_id") UUID testId,
			@JsonAlias("variant_key") String variantKey,
			@JsonAlias("traffic_weight") int trafficWeight,
			@JsonAlias("headline_text") String headlineText,
			@JsonAlias("cta_text") String ctaText,
			@JsonAlias("banner_image_url") String bannerImageUrl,
			@JsonAlias("button_position") String buttonPosition,
			int impressions,
			@JsonAlias("survey_completions") int surveyCompletions,
			@JsonAlias("google_clicks") int googleClicks) {
	}
}
