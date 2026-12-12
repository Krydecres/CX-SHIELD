package com.cxshield.backend.report;

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.stereotype.Repository;

import com.cxshield.backend.db.Db;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Số liệu D5-01 tính từ survey_sessions / survey_responses, cùng số liệu Google trong bảng metrics.
 * Gọi bằng token người dùng nên RLS giới hạn dữ liệu theo chi nhánh được xem.
 */
@Repository
public class DashboardRepository {

	private final Db db;

	public DashboardRepository(Db db) {
		this.db = db;
	}

	public SurveyStats getSurveyStats(String token, UUID businessId, UUID branchId, LocalDate from, LocalDate to) {
		return db.value(db.user(token), SurveyStats.class, """
				select to_json(get_dashboard_stats(p_business_id => ?, p_branch_id => ?::uuid, p_from => ?::date,
				                                   p_to => ?::date))::text
				""", businessId, branchId, from, to);
	}

	public List<MetricRow> findGoogleMetrics(String token, UUID businessId, UUID branchId, LocalDate from, LocalDate to) {
		return db.list(db.user(token), MetricRow.class, """
				select m.branch_id, m.period_start, m.google_review_count, m.google_avg_rating
				from metrics m
				join branches b on b.id = m.branch_id
				where b.business_id = ? and m.period_start between ? and ?
				  and (?::uuid is null or m.branch_id = ?::uuid)
				order by m.period_start
				""", businessId, from, to, branchId, branchId);
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record SurveyStats(long scanCount, long ratedCount, long satisfiedCount, long googleRedirectCount,
			List<WeeklyStats> weekly) {
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record WeeklyStats(LocalDate weekStart, long scanCount, long ratedCount, long satisfiedCount,
			long googleRedirectCount) {
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record MetricRow(@JsonProperty("branch_id") UUID branchId, @JsonProperty("period_start") LocalDate periodStart,
			@JsonProperty("google_review_count") Integer googleReviewCount,
			@JsonProperty("google_avg_rating") Double googleAvgRating) {
	}

}
