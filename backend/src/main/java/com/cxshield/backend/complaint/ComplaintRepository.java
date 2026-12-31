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
			       f.consent_at is not null as has_contact_consent,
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
				select t.id, t.feedback_id, t.assigned_to_user_id, t.status, t.priority, t.resolution_note,
				       t.compensation_voucher_id, t.compensation_reward_id, v.code as compensation_voucher_code,
				       cr.status as compensation_delivery_status, cr.error_message as compensation_delivery_error, t.updated_at
				from incident_tickets t left join vouchers v on v.id = t.compensation_voucher_id
				left join compensation_requests cr on cr.feedback_id = t.feedback_id
				where t.feedback_id = any(?::uuid[])
				order by t.updated_at desc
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
		// Đọc bằng service role vì RLS của bảng users giấu tên đồng nghiệp; quyền xem khiếu nại đã được kiểm tra trước.
		return db.list(db.service(), TicketLogRow.class, """
				select l.id, l.user_id, coalesce(nullif(u.full_name, ''), u.email) as actor_name, l.action, l.created_at
				from ticket_logs l
				left join users u on u.id = l.user_id
				where l.ticket_id = ?
				order by l.created_at asc, l.id asc
				""", ticketId);
	}

	public List<TicketLogRow> findActivities(UUID feedbackId) {
		return db.list(db.service(), TicketLogRow.class, """
				select a.id, a.actor_user_id as user_id, coalesce(nullif(u.full_name, ''), u.email, 'Hệ thống') as actor_name,
				       a.message as action, a.created_at
				from complaint_activities a left join users u on u.id = a.actor_user_id
				where a.feedback_id = ? order by a.created_at asc, a.id asc
				""", feedbackId);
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

	public void insertCustomerMessage(Map<String, Object> values) {
		db.insert(db.service(), "complaint_messages", values);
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
			@JsonProperty("voice_duration_seconds") Integer voiceDurationSeconds,
			@JsonProperty("has_contact_consent") boolean hasContactConsent) {

		public ComplaintRow(UUID id, UUID branchId, UUID responseId, String customerPhone, String commentText,
				String transcriptText, String sttStatus, boolean urgentCallback, Integer urgencyLevel, String status,
				java.time.Instant submittedAt, SurveyResponseSummary surveyResponse,
				String voiceRecordUrl, Integer voiceDurationSeconds) {
			this(id, branchId, responseId, customerPhone, commentText, transcriptText, sttStatus, urgentCallback,
					urgencyLevel, status, submittedAt, surveyResponse, voiceRecordUrl, voiceDurationSeconds, false);
		}

		public ComplaintRow(UUID id, UUID branchId, UUID responseId, String customerPhone, String commentText,
				String transcriptText, String sttStatus, boolean urgentCallback, Integer urgencyLevel, String status,
				java.time.Instant submittedAt, SurveyResponseSummary surveyResponse) {
			this(id, branchId, responseId, customerPhone, commentText, transcriptText, sttStatus, urgentCallback,
					urgencyLevel, status, submittedAt, surveyResponse, null, null, false);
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
			@JsonProperty("compensation_reward_id") UUID compensationRewardId,
			@JsonProperty("compensation_voucher_code") String compensationVoucherCode,
			@JsonProperty("compensation_delivery_status") String compensationDeliveryStatus,
			@JsonProperty("compensation_delivery_error") String compensationDeliveryError,
			@JsonProperty("updated_at") java.time.Instant updatedAt) {

		public IncidentTicketRow(UUID id, UUID feedbackId, UUID assignedToUserId, String status, String priority,
				String resolutionNote, UUID compensationVoucherId, java.time.Instant updatedAt) {
			this(id, feedbackId, assignedToUserId, status, priority, resolutionNote, compensationVoucherId, null, null,
				null, null, updatedAt);
		}
	}
}
