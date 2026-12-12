package com.cxshield.backend.report;

import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.cxshield.backend.db.Db;
import com.cxshield.backend.report.DashboardRepository.MetricRow;
import com.cxshield.backend.report.DashboardRepository.SurveyStats;

class DashboardRepositoryTest {

	private static final UUID BUSINESS_ID = UUID.randomUUID();
	private static final UUID BRANCH_ID = UUID.randomUUID();
	private static final LocalDate FROM = LocalDate.of(2026, 11, 2);
	private static final LocalDate TO = LocalDate.of(2026, 11, 6);
	private static final Db.Session USER = new Db.Session("authenticated", "{}");

	private Db db;
	private DashboardRepository repository;

	@BeforeEach
	void setUp() {
		db = mock(Db.class);
		when(db.user("token")).thenReturn(USER);
		repository = new DashboardRepository(db);
	}

	@Test
	void surveyStatsCallsFunctionWithNullBranchForAllBranches() {
		repository.getSurveyStats("token", BUSINESS_ID, null, FROM, TO);

		verify(db).value(eq(USER), eq(SurveyStats.class), contains("get_dashboard_stats("), eq(BUSINESS_ID), isNull(),
				eq(FROM), eq(TO));
	}

	@Test
	void metricsFilterByBusinessAndPeriod() {
		repository.findGoogleMetrics("token", BUSINESS_ID, null, FROM, TO);

		verify(db).list(eq(USER), eq(MetricRow.class),
				contains("where b.business_id = ? and m.period_start between ? and ?"), eq(BUSINESS_ID), eq(FROM),
				eq(TO), isNull(), isNull());
	}

	@Test
	void metricsFilterByBranchWhenSelected() {
		repository.findGoogleMetrics("token", BUSINESS_ID, BRANCH_ID, FROM, TO);

		verify(db).list(eq(USER), eq(MetricRow.class), contains("m.branch_id = ?::uuid"), eq(BUSINESS_ID), eq(FROM),
				eq(TO), eq(BRANCH_ID), eq(BRANCH_ID));
	}

}
