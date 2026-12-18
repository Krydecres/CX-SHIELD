package com.cxshield.backend.complaint;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Repository;

import com.cxshield.backend.db.Db;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

@Repository
public class ComplaintRepository {

	/** Góp ý (feedbacks) kèm số sao, thời điểm đánh giá, mã bàn và tệp ghi âm (E20.3); chỉ lấy đánh giá 1–3 sao. */
	private static final String COMPLAINT_SELECT = """
			select f.id, f.branch_id, f.response_id, f.customer_phone, f.comment_text, f.transcript_text, f.stt_status,
			       f.voice_record_url, f.voice_duration_seconds,
			       f.is_urgent_callback, f.urgency_level, f.status, f.submitted_at,
			       json_build_object('star_rating', r.star_rating, 'rated_at', r.rated_at,
			                         'survey_sessions', json_build_object('table_or_area_code', s.table_or_area_code))
			           as survey_responses
			from feedbacks f
			join survey_responses r on r.id = f.response_id
			join survey_sessions s on s.id = r.session_id
			where r.star_rating <= 3
			""";

	private final Db db;

	public ComplaintRepository(Db db) {
		this.db = db;
	}

	public List<ComplaintRow> findByBranch(String token, UUID businessId, UUID branchId) {
		return db.list(db.user(token), ComplaintRow.class,
				COMPLAINT_SELECT + " and f.business_id = ? and f.branch_id = ? order by f.submitted_at desc limit 100",
				businessId, branchId);
	}

	public Optional<ComplaintRow> findById(String token, UUID businessId, UUID branchId, UUID feedbackId) {
		return db.one(db.user(token), ComplaintRow.class,
				COMPLAINT_SELECT + " and f.id = ? and f.business_id = ? and f.branch_id = ?", feedbackId, businessId,
				branchId);
	}

	public List<IncidentTicketRow> findTickets(String token, List<UUID> feedbackIds) {
		if (feedbackIds.isEmpty()) {
			return List.of();
		}
		return db.list(db.user(token), IncidentTicketRow.class, """
				select id, feedback_id, assigned_to_user_id, status, priority, resolution_note, compensation_voucher_id,
				       updated_at
				from incident_tickets
				where feedback_id = any(?::uuid[])
				order by updated_at desc
				""", feedbackIds);
	}

	public Optional<IncidentTicketRow> insertTicket(String token, Map<String, Object> values) {
		return db.insertReturning(db.user(token), IncidentTicketRow.class, "incident_tickets", values);
	}

	public Optional<IncidentTicketRow> updateTicket(String token, UUID ticketId, Map<String, Object> values) {
		return db.updateColumnsReturning(db.user(token), IncidentTicketRow.class, "incident_tickets", values, "id = ?",
				ticketId)
			.stream()
			.findFirst();
	}

	public void insertLog(String token, Map<String, Object> values) {
		db.insert(db.user(token), "ticket_logs", values);
	}

	/** SCRUM-165 (E18.2): nhật ký xử lý của ticket theo thứ tự thời gian, kèm tên người thao tác. */
	public List<TicketLogRow> findLogs(String token, UUID ticketId) {
		return db.list(db.user(token), TicketLogRow.class, """
				select l.id, l.user_id, u.full_name as actor_name, l.action, l.created_at
				from ticket_logs l
				left join users u on u.id = l.user_id
				where l.ticket_id = ?
				order by l.created_at asc, l.id asc
				""", ticketId);
	}

	/**
	 * SCRUM-301 (E20.3): cập nhật thông tin tệp âm thanh đính kèm của hồ sơ khiếu nại (feedbacks).
	 * Quyền OWNER / BRANCH_MANAGER và phạm vi chi nhánh đã được ComplaintService xác minh trước khi gọi.
	 */
	public int updateFeedbackVoice(UUID businessId, UUID branchId, UUID feedbackId, Map<String, Object> values) {
		return db.updateColumns(db.service(), "feedbacks", values,
				"id = ? and business_id = ? and branch_id = ?", feedbackId, businessId, branchId);
	}

	/**
	 * SCRUM-165 (E18.2): thông báo trong ứng dụng cho nhân sự được phân công / leo thang.
	 * Ghi bằng service session vì bảng notifications bật RLS; quyền đã được
	 * ComplaintService kiểm tra trước khi gọi.
	 */
	public void insertNotification(Map<String, Object> values) {
		db.insert(db.service(), "notifications", values);
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record TicketLogRow(
			UUID id,
			@JsonProperty("user_id") UUID userId,
			@JsonProperty("actor_name") String actorName,
			String action,
			@JsonProperty("created_at") java.time.Instant createdAt) {
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record ComplaintRow(
			UUID id,
			@JsonProperty("branch_id") UUID branchId,
			@JsonProperty("response_id") UUID responseId,
			@JsonProperty("customer_phone") String customerPhone,
			@JsonProperty("comment_text") String commentText,
			@JsonProperty("transcript_text") String transcriptText,
			@JsonProperty("stt_status") String sttStatus,
			@JsonProperty("is_urgent_callback") boolean urgentCallback,
			@JsonProperty("urgency_level") Integer urgencyLevel,
			String status,
			@JsonProperty("submitted_at") java.time.Instant submittedAt,
			@JsonProperty("survey_responses") SurveyResponseSummary surveyResponse,
			@JsonProperty("voice_record_url") String voiceRecordUrl,
			@JsonProperty("voice_duration_seconds") Integer voiceDurationSeconds) {

		public ComplaintRow(UUID id, UUID branchId, UUID responseId, String customerPhone, String commentText,
				String transcriptText, String sttStatus, boolean urgentCallback, Integer urgencyLevel, String status,
				java.time.Instant submittedAt, SurveyResponseSummary surveyResponse) {
			this(id, branchId, responseId, customerPhone, commentText, transcriptText, sttStatus, urgentCallback,
					urgencyLevel, status, submittedAt, surveyResponse, null, null);
		}
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record SurveyResponseSummary(
			@JsonProperty("star_rating") Integer starRating,
			@JsonProperty("rated_at") java.time.Instant ratedAt,
			@JsonProperty("survey_sessions") SurveySessionSummary surveySession) {
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record SurveySessionSummary(@JsonProperty("table_or_area_code") String tableOrAreaCode) {
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record IncidentTicketRow(
			UUID id,
			@JsonProperty("feedback_id") UUID feedbackId,
			@JsonProperty("assigned_to_user_id") UUID assignedToUserId,
			String status,
			String priority,
			@JsonProperty("resolution_note") String resolutionNote,
			@JsonProperty("compensation_voucher_id") UUID compensationVoucherId,
			@JsonProperty("updated_at") java.time.Instant updatedAt) {
	}
}
