package com.cxshield.backend.report;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Repository;

import com.cxshield.backend.db.Db;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Số liệu so sánh chi nhánh (E3.2 · D5-02). Gọi bằng token người dùng nên RLS chỉ trả chi nhánh người đó được xem.
 * Ngày tính theo giờ Việt Nam.
 */
@Repository
public class BranchComparisonRepository {

	private final Db db;

	public BranchComparisonRepository(Db db) {
		this.db = db;
	}

	/** Lượt quét, lượt đánh giá, lượt 4–5 sao, lượt chuyển sang kênh đánh giá — theo chi nhánh. */
	public List<FunnelRow> findFunnel(String token, UUID businessId, LocalDate from, LocalDate to) {
		return db.list(db.user(token), FunnelRow.class, """
				select s.branch_id,
				       count(*)::int as scan_count,
				       count(r.star_rating)::int as rated_count,
				       (count(*) filter (where r.star_rating >= 4))::int as satisfied_count,
				       (count(*) filter (where r.redirect_clicked_at is not null))::int as redirect_count
				from survey_sessions s
				left join survey_responses r on r.session_id = s.id
				where s.business_id = ? and s.branch_id is not null
				  and (s.started_at at time zone 'Asia/Ho_Chi_Minh')::date between ? and ?
				group by s.branch_id
				""", businessId, from, to);
	}

	/**
	 * Khiếu nại = góp ý gắn lượt đánh giá 1–3 sao (giống D4-04). Đã xử lý = phiếu xử lý mới nhất ở trạng thái
	 * resolved / closed; thời gian xử lý tính từ lúc khách gửi góp ý tới lần cập nhật cuối của phiếu đó.
	 */
	public List<ComplaintRow> findComplaints(String token, UUID businessId, LocalDate from, LocalDate to) {
		return db.list(db.user(token), ComplaintRow.class, """
				select f.branch_id,
				       count(*)::int as complaint_count,
				       (count(*) filter (where t.status in ('resolved', 'closed')))::int as resolved_count,
				       avg(extract(epoch from (t.updated_at - coalesce(f.submitted_at, f.created_at))) / 60.0)
				           filter (where t.status in ('resolved', 'closed')) as avg_resolve_minutes
				from feedbacks f
				join survey_responses r on r.id = f.response_id
				left join lateral (
				    select it.status, it.updated_at
				    from incident_tickets it
				    where it.feedback_id = f.id
				    order by it.updated_at desc
				    limit 1
				) t on true
				where r.star_rating <= 3 and f.business_id = ? and f.branch_id is not null
				  and (coalesce(f.submitted_at, f.created_at) at time zone 'Asia/Ho_Chi_Minh')::date between ? and ?
				group by f.branch_id
				""", businessId, from, to);
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record FunnelRow(@JsonProperty("branch_id") UUID branchId, @JsonProperty("scan_count") long scanCount,
			@JsonProperty("rated_count") long ratedCount, @JsonProperty("satisfied_count") long satisfiedCount,
			@JsonProperty("redirect_count") long redirectCount) {
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record ComplaintRow(@JsonProperty("branch_id") UUID branchId,
			@JsonProperty("complaint_count") long complaintCount, @JsonProperty("resolved_count") long resolvedCount,
			@JsonProperty("avg_resolve_minutes") Double avgResolveMinutes) {
	}

}
