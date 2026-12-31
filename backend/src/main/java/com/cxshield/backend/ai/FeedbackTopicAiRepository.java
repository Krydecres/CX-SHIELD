package com.cxshield.backend.ai;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Repository;

import com.cxshield.backend.db.Db;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Chủ đề góp ý, gán chủ đề và báo cáo AI (E11.1 · D5-03). Dịch vụ đã kiểm quyền; mọi truy vấn lọc theo cơ sở.
 * Góp ý tiêu cực = góp ý gắn lượt đánh giá 1–3 sao có nội dung chữ (gõ hoặc giọng nói đã chuyển chữ).
 */
@Repository
public class FeedbackTopicAiRepository {

	private static final String TEXT = "nullif(trim(coalesce(f.comment_text, f.content_text, f.transcript_text, '')), '')";

	private final Db db;

	public FeedbackTopicAiRepository(Db db) {
		this.db = db;
	}

	// ------------------------------------------------------------------ Chủ đề

	public List<TopicRow> findTopics(UUID businessId) {
		return db.list(db.service(), TopicRow.class,
				"select id, name, is_active from feedback_topics where business_id = ? order by created_at, name",
				businessId);
	}

	public Optional<TopicRow> insertTopic(UUID businessId, String name) {
		return db.insertReturning(db.service(), TopicRow.class, "feedback_topics",
				Map.of("business_id", businessId, "name", name, "is_active", true));
	}

	/** Tạo chủ đề mặc định; bỏ qua nếu đã có, vì màn D5-03 gọi song song nhiều API lúc cơ sở mở lần đầu. */
	public void insertTopicIfAbsent(UUID businessId, String name) {
		db.update(db.service(),
				"insert into feedback_topics (business_id, name, is_active) values (?, ?, true) on conflict do nothing",
				businessId, name);
	}

	public int updateTopic(UUID businessId, UUID topicId, Map<String, Object> values) {
		return db.updateColumns(db.service(), "feedback_topics", values, "business_id = ? and id = ?", businessId,
				topicId);
	}

	// ------------------------------------------------------------------ Góp ý

	public List<FeedbackRow> findUnlabeled(UUID businessId, UUID branchId, Instant from, Instant to, int limit) {
		return db.list(db.service(), FeedbackRow.class, "select f.id, " + TEXT + " as text, r.star_rating, br.name as branch_name"
				+ """
						 from feedbacks f
						join survey_responses r on r.id = f.response_id
						left join branches br on br.id = f.branch_id
						where f.business_id = ? and (?::uuid is null or f.branch_id = ?::uuid) and r.star_rating <= 3
						  and coalesce(f.submitted_at, f.created_at) >= ? and coalesce(f.submitted_at, f.created_at) < ?
						  and not exists (select 1 from feedback_topic_links l where l.feedback_id = f.id)
						""" + " and " + TEXT + " is not null order by coalesce(f.submitted_at, f.created_at) desc limit ?",
				businessId, branchId, branchId, from, to, limit);
	}

	public boolean feedbackBelongs(UUID businessId, UUID feedbackId) {
		return db.one(db.service(), IdRow.class, "select id from feedbacks where id = ? and business_id = ?", feedbackId,
				businessId).isPresent();
	}

	public void replaceLinks(UUID feedbackId, List<UUID> topicIds, String source, Double confidence, boolean manual) {
		db.update(db.service(), "delete from feedback_topic_links where feedback_id = ?", feedbackId);
		for (UUID topicId : topicIds) {
			db.update(db.service(), """
					insert into feedback_topic_links (feedback_id, topic_id, source, confidence, edited_manually)
					values (?, ?, ?, ?, ?) on conflict do nothing
					""", feedbackId, topicId, source, confidence, manual);
		}
	}

	/** Thống kê trong khoảng: tổng góp ý tiêu cực có nội dung, số đã gán chủ đề, và số theo chủ đề. */
	public Counts counts(UUID businessId, UUID branchId, Instant from, Instant to) {
		return db.one(db.service(), Counts.class, "select count(*) as negative, count(*) filter (where exists ("
				+ "select 1 from feedback_topic_links l where l.feedback_id = f.id)) as labeled" + """
						 from feedbacks f
						join survey_responses r on r.id = f.response_id
						where f.business_id = ? and (?::uuid is null or f.branch_id = ?::uuid) and r.star_rating <= 3
						  and coalesce(f.submitted_at, f.created_at) >= ? and coalesce(f.submitted_at, f.created_at) < ?
						""" + " and " + TEXT + " is not null", businessId, branchId, branchId, from, to)
			.orElse(new Counts(0, 0));
	}

	public List<TopicCount> topicCounts(UUID businessId, UUID branchId, Instant from, Instant to) {
		return db.list(db.service(), TopicCount.class, """
				select l.topic_id, count(distinct f.id) as total,
				       count(distinct f.id) filter (where r.star_rating = 1) as one_star
				from feedback_topic_links l
				join feedbacks f on f.id = l.feedback_id
				join survey_responses r on r.id = f.response_id
				where f.business_id = ? and (?::uuid is null or f.branch_id = ?::uuid) and r.star_rating <= 3
				  and coalesce(f.submitted_at, f.created_at) >= ? and coalesce(f.submitted_at, f.created_at) < ?
				group by l.topic_id
				""", businessId, branchId, branchId, from, to);
	}

	public List<LabeledFeedbackRow> findFeedbacks(UUID businessId, UUID branchId, UUID topicId, Instant from,
			Instant to, int limit) {
		return db.list(db.service(), LabeledFeedbackRow.class, "select f.id, " + TEXT + " as text, r.star_rating,"
				+ """
						 br.name as branch_name, coalesce(f.submitted_at, f.created_at) as submitted_at,
						       coalesce((select json_agg(json_build_object('id', t.id, 'name', t.name, 'source', l.source,
						                                                   'confidence', l.confidence) order by t.name)
						                 from feedback_topic_links l join feedback_topics t on t.id = l.topic_id
						                 where l.feedback_id = f.id), '[]'::json) as topics
						from feedbacks f
						join survey_responses r on r.id = f.response_id
						left join branches br on br.id = f.branch_id
						where f.business_id = ? and (?::uuid is null or f.branch_id = ?::uuid) and r.star_rating <= 3
						  and coalesce(f.submitted_at, f.created_at) >= ? and coalesce(f.submitted_at, f.created_at) < ?
						  and (?::uuid is null or exists (select 1 from feedback_topic_links l2
						                                  where l2.feedback_id = f.id and l2.topic_id = ?::uuid))
						""" + " and " + TEXT + " is not null order by coalesce(f.submitted_at, f.created_at) desc limit ?",
				businessId, branchId, branchId, from, to, topicId, topicId, limit);
	}

	/** Khiếu nại đã giải quyết / đóng trong khoảng, kèm ghi chú xử lý và chủ đề đã gán. */
	public List<ClosedComplaintRow> findClosedComplaints(UUID businessId, Instant from, Instant to, int limit) {
		return db.list(db.service(), ClosedComplaintRow.class, "select " + TEXT + " as text, r.star_rating,"
				+ """
						 br.name as branch_name, t.resolution_note, t.updated_at as closed_at,
						       coalesce((select string_agg(tp.name, ', ' order by tp.name)
						                 from feedback_topic_links l join feedback_topics tp on tp.id = l.topic_id
						                 where l.feedback_id = f.id), '') as topics
						from incident_tickets t
						join feedbacks f on f.id = t.feedback_id
						left join survey_responses r on r.id = f.response_id
						left join branches br on br.id = f.branch_id
						where f.business_id = ? and t.status in ('resolved', 'closed')
						  and t.updated_at >= ? and t.updated_at < ?
						order by t.updated_at desc limit ?
						""", businessId, from, to, limit);
	}

	// ------------------------------------------------------------------ Báo cáo AI

	public Optional<ReportRow> insertReport(Map<String, Object> columns) {
		return db.insertReturning(db.service(), ReportRow.class, "ai_reports", columns);
	}

	public List<ReportRow> findReports(UUID businessId, String type, int limit) {
		return db.list(db.service(), ReportRow.class, """
				select id, type, period, summary, details, confidence, sent_at, created_at
				from ai_reports where business_id = ? and type = ? order by created_at desc limit ?
				""", businessId, type, limit);
	}

	// ------------------------------------------------------------------ Dòng

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record TopicRow(UUID id, String name, @JsonProperty("is_active") Boolean active) {

		public boolean isActive() {
			return active == null || active;
		}
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record FeedbackRow(UUID id, String text, @JsonProperty("star_rating") Integer starRating,
			@JsonProperty("branch_name") String branchName) {
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record Counts(long negative, long labeled) {
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record TopicCount(@JsonProperty("topic_id") UUID topicId, long total, @JsonProperty("one_star") long oneStar) {
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record TopicRef(UUID id, String name, String source, Double confidence) {
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record LabeledFeedbackRow(UUID id, String text, @JsonProperty("star_rating") Integer starRating,
			@JsonProperty("branch_name") String branchName, @JsonProperty("submitted_at") Instant submittedAt,
			List<TopicRef> topics) {
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record ClosedComplaintRow(String text, @JsonProperty("star_rating") Integer starRating,
			@JsonProperty("branch_name") String branchName, @JsonProperty("resolution_note") String resolutionNote,
			@JsonProperty("closed_at") Instant closedAt, String topics) {
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record ReportRow(UUID id, String type, String period, String summary, Map<String, Object> details,
			String confidence, @JsonProperty("sent_at") Instant sentAt, @JsonProperty("created_at") Instant createdAt) {
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record IdRow(UUID id) {
	}

}
