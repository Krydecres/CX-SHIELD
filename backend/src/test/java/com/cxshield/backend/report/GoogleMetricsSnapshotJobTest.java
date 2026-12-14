package com.cxshield.backend.report;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.cxshield.backend.db.Db;
import com.cxshield.backend.funnel.GooglePlacesClient;
import com.cxshield.backend.funnel.GooglePlacesClient.PlaceStats;
import com.cxshield.backend.report.GoogleMetricsSnapshotJob.PlatformRow;

class GoogleMetricsSnapshotJobTest {

	private static final UUID BRANCH_ID = UUID.randomUUID();

	private Db db;
	private GooglePlacesClient places;
	private GoogleMetricsSnapshotJob job;

	@BeforeEach
	void setUp() {
		db = mock(Db.class);
		places = mock(GooglePlacesClient.class);
		// 06/11/2026 là thứ Sáu.
		job = new GoogleMetricsSnapshotJob(db, places, Clock.fixed(Instant.parse("2026-11-06T03:00:00Z"), ZoneOffset.UTC));
		when(db.isEnabled()).thenReturn(true);
		when(db.service()).thenReturn(Db.Session.SERVICE);
		when(places.isEnabled()).thenReturn(true);
		when(db.list(eq(Db.Session.SERVICE), eq(PlatformRow.class), anyString()))
			.thenReturn(List.of(new PlatformRow(BRANCH_ID, "place-1")));
	}

	@Test
	void savesStatsIntoCurrentWeek() {
		when(places.lookupStats("place-1")).thenReturn(Optional.of(new PlaceStats(120, 4.6)));

		job.snapshot();

		verify(db).update(eq(Db.Session.SERVICE), contains("on conflict (branch_id, period_start, period_end)"),
				eq(BRANCH_ID), eq(LocalDate.of(2026, 11, 2)), eq(LocalDate.of(2026, 11, 8)), eq(120), eq(4.6));
	}

	@Test
	void skipsBranchWithoutGoogleData() {
		when(places.lookupStats("place-1")).thenReturn(Optional.empty());

		job.snapshot();

		verify(db, never()).update(any(), anyString(), any(Object[].class));
	}

	@Test
	void doesNothingWithoutDatabaseConfig() {
		when(db.isEnabled()).thenReturn(false);

		job.snapshot();

		verify(places, never()).lookupStats(anyString());
	}

	@Test
	void doesNothingWithoutPlacesKey() {
		when(places.isEnabled()).thenReturn(false);

		job.snapshot();

		verify(places, never()).lookupStats(anyString());
	}

}
