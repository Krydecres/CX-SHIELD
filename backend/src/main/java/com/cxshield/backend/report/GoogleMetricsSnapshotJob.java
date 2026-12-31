package com.cxshield.backend.report;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.TemporalAdjusters;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.cxshield.backend.db.Db;
import com.cxshield.backend.funnel.GooglePlacesClient;
import com.cxshield.backend.funnel.GooglePlacesClient.PlaceStats;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Mỗi ngày lưu số đánh giá và điểm sao Google của từng chi nhánh vào dòng metrics của tuần hiện tại.
 * Cần GOOGLE_PLACES_API_KEY và DB_PASSWORD (kết nối JDBC); thiếu thì bỏ qua và Dashboard hiện "Chưa có dữ liệu".
 */
@Component
public class GoogleMetricsSnapshotJob {

	private static final Logger log = LoggerFactory.getLogger(GoogleMetricsSnapshotJob.class);
	private static final ZoneId VIETNAM = ZoneId.of("Asia/Ho_Chi_Minh");

	private final Db db;
	private final GooglePlacesClient placesClient;
	private final Clock clock;

	@Autowired
	public GoogleMetricsSnapshotJob(Db db, GooglePlacesClient placesClient) {
		this(db, placesClient, Clock.system(VIETNAM));
	}

	GoogleMetricsSnapshotJob(Db db, GooglePlacesClient placesClient, Clock clock) {
		this.db = db;
		this.placesClient = placesClient;
		this.clock = clock;
	}

	/** Chế độ dữ liệu mẫu: cập nhật ngay khi khởi động để Dashboard có số, không phải chờ tới 1 giờ sáng. */
	@EventListener(ApplicationReadyEvent.class)
	public void snapshotSampleOnStartup() {
		if (placesClient.isSample()) {
			snapshot();
		}
	}

	@Scheduled(cron = "0 0 1 * * *", zone = "Asia/Ho_Chi_Minh")
	public void snapshot() {
		if (!db.isEnabled() || !placesClient.isEnabled()) {
			return;
		}
		LocalDate today = LocalDate.now(clock);
		LocalDate weekStart = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
		List<PlatformRow> platforms = db.list(db.service(), PlatformRow.class, """
				select branch_id, google_place_id from review_platforms
				where platform_name = 'GOOGLE' and is_active = true and google_place_id is not null
				""");
		for (PlatformRow platform : platforms) {
			placesClient.lookupStats(platform.googlePlaceId())
				.ifPresent(stats -> save(platform.branchId(), weekStart, stats));
		}
		log.info("Đã cập nhật số liệu Google cho {} chi nhánh", platforms.size());
	}

	private void save(UUID branchId, LocalDate weekStart, PlaceStats stats) {
		db.update(db.service(), """
				insert into metrics (branch_id, period_start, period_end, google_review_count, google_avg_rating)
				values (?, ?, ?, ?, ?)
				on conflict (branch_id, period_start, period_end)
				do update set google_review_count = excluded.google_review_count,
				              google_avg_rating = excluded.google_avg_rating
				""", branchId, weekStart, weekStart.plusDays(6), stats.reviewCount(), stats.rating());
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	record PlatformRow(@JsonProperty("branch_id") UUID branchId, @JsonProperty("google_place_id") String googlePlaceId) {
	}

}
