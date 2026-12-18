package com.cxshield.backend.report.returning;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Repository;

import com.cxshield.backend.config.SmokeTestMode;
import com.cxshield.backend.db.DatabaseException;
import com.cxshield.backend.db.Db;
import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/**
 * SCRUM-293 (E31.2 / D5-06): Đọc dữ liệu từ view public.v_returning_detractors (hỗ trợ SmokeTestMode).
 */
@Repository
public class ReturningCustomerRepository {

	private final Db db;
	private final boolean smokeMode;
	private final List<DetractorReturnRow> testStore = new ArrayList<>();

	public ReturningCustomerRepository() {
		this(null, true);
	}

	@Autowired
	public ReturningCustomerRepository(Db db, @Autowired(required = false) SmokeTestMode smokeTestMode) {
		this(db, smokeTestMode != null && smokeTestMode.isEnabled());
	}

	ReturningCustomerRepository(Db db, boolean smokeMode) {
		this.db = db;
		this.smokeMode = smokeMode || db == null || !db.isEnabled();
	}

	public List<DetractorReturnRow> findByBusiness(UUID businessId, UUID branchId, Instant since) {
		if (businessId == null) {
			return List.of();
		}
		if (smokeMode) {
			synchronized (testStore) {
				return testStore.stream()
					.filter(r -> businessId.equals(r.businessId()))
					.filter(r -> branchId == null || branchId.equals(r.branchId()))
					.filter(r -> since == null || r.firstNegativeAt() == null || !r.firstNegativeAt().isBefore(since))
					.sorted(Comparator.comparing(DetractorReturnRow::lastReturnAt,
							Comparator.nullsLast(Comparator.reverseOrder())))
					.toList();
			}
		}
		try {
			if (branchId != null) {
				return db.list(db.service(), DetractorReturnRow.class, """
						select business_id, branch_id, branch_name, customer_key, customer_name, customer_phone,
						       initial_star_rating, first_negative_at, return_visit_count, returned,
						       last_return_at, latest_star_rating, improved_to_satisfied
						from v_returning_detractors
						where business_id = ? and branch_id = ? and first_negative_at >= ?
						order by returned desc, last_return_at desc nulls last, first_negative_at desc
						""", businessId, branchId, since);
			}
			return db.list(db.service(), DetractorReturnRow.class, """
					select business_id, branch_id, branch_name, customer_key, customer_name, customer_phone,
					       initial_star_rating, first_negative_at, return_visit_count, returned,
					       last_return_at, latest_star_rating, improved_to_satisfied
					from v_returning_detractors
					where business_id = ? and first_negative_at >= ?
					order by returned desc, last_return_at desc nulls last, first_negative_at desc
					""", businessId, since);
		}
		catch (DatabaseException ex) {
			return List.of();
		}
	}

	void addForTest(DetractorReturnRow row) {
		synchronized (testStore) {
			testStore.add(row);
		}
	}

	void clearForTest() {
		synchronized (testStore) {
			testStore.clear();
		}
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record DetractorReturnRow(
			@JsonAlias("business_id") UUID businessId,
			@JsonAlias("branch_id") UUID branchId,
			@JsonAlias("branch_name") String branchName,
			@JsonAlias("customer_key") String customerKey,
			@JsonAlias("customer_name") String customerName,
			@JsonAlias("customer_phone") String customerPhone,
			@JsonAlias("initial_star_rating") int initialStarRating,
			@JsonAlias("first_negative_at") Instant firstNegativeAt,
			@JsonAlias("return_visit_count") int returnVisitCount,
			boolean returned,
			@JsonAlias("last_return_at") Instant lastReturnAt,
			@JsonAlias("latest_star_rating") Integer latestStarRating,
			@JsonAlias("improved_to_satisfied") boolean improvedToSatisfied) {
	}
}
