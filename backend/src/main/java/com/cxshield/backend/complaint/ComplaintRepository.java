package com.cxshield.backend.complaint;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Repository;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.cxshield.backend.supabase.SupabaseDataClient;

@Repository
public class ComplaintRepository {

	private static final String COMPLAINT_COLUMNS = "id,branch_id,response_id,customer_phone,comment_text,transcript_text,"
			+ "stt_status,is_urgent_callback,urgency_level,status,submitted_at,"
			+ "survey_responses!inner(star_rating,rated_at,survey_sessions!inner(table_or_area_code))";
	private static final ParameterizedTypeReference<List<ComplaintRow>> COMPLAINT_ROWS = new ParameterizedTypeReference<>() {
	};
	private static final ParameterizedTypeReference<List<IncidentTicketRow>> TICKET_ROWS = new ParameterizedTypeReference<>() {
	};

	private final SupabaseDataClient supabase;

	public ComplaintRepository(SupabaseDataClient supabase) {
		this.supabase = supabase;
	}

	public List<ComplaintRow> findByBranch(String token, UUID businessId, UUID branchId) {
		return supabase.select(token, "feedbacks", Map.of(
				"select", COMPLAINT_COLUMNS,
				"business_id", "eq." + businessId,
				"branch_id", "eq." + branchId,
				"survey_responses.star_rating", "lte.3",
				"order", "submitted_at.desc",
				"limit", "100"), COMPLAINT_ROWS);
	}

	public Optional<ComplaintRow> findById(String token, UUID businessId, UUID branchId, UUID feedbackId) {
		return supabase.select(token, "feedbacks", Map.of(
				"select", COMPLAINT_COLUMNS,
				"id", "eq." + feedbackId,
				"business_id", "eq." + businessId,
				"branch_id", "eq." + branchId,
				"survey_responses.star_rating", "lte.3"), COMPLAINT_ROWS)
			.stream()
			.findFirst();
	}

	public List<IncidentTicketRow> findTickets(String token, List<UUID> feedbackIds) {
		if (feedbackIds.isEmpty()) {
			return List.of();
		}
		String ids = feedbackIds.stream().map(UUID::toString).collect(java.util.stream.Collectors.joining(",", "in.(", ")"));
		return supabase.select(token, "incident_tickets", Map.of(
				"select", "id,feedback_id,assigned_to_user_id,status,priority,resolution_note,compensation_voucher_id,updated_at",
				"feedback_id", ids,
				"order", "updated_at.desc"), TICKET_ROWS);
	}

	public Optional<IncidentTicketRow> insertTicket(String token, Map<String, Object> values) {
		return supabase.insert(token, "incident_tickets", values, TICKET_ROWS).stream().findFirst();
	}

	public Optional<IncidentTicketRow> updateTicket(String token, UUID ticketId, Map<String, Object> values) {
		return supabase.update(token, "incident_tickets", Map.of("id", "eq." + ticketId), values, TICKET_ROWS)
			.stream()
			.findFirst();
	}

	public void insertLog(String token, Map<String, Object> values) {
		supabase.insertWithoutReturn(token, "ticket_logs", values);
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
			@JsonProperty("survey_responses") SurveyResponseSummary surveyResponse) {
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
