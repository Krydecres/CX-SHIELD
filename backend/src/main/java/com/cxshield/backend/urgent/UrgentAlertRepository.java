package com.cxshield.backend.urgent;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Repository;

import com.cxshield.backend.db.Db;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

/** Cảnh báo khẩn (E26.2 · X4-03). Dịch vụ kiểm quyền trước khi gọi; dùng phiên service, luôn lọc theo chi nhánh. */
@Repository
public class UrgentAlertRepository {

	static final String TYPE_PREFIX = "URGENT_";

	private final Db db;

	public UrgentAlertRepository(Db db) {
		this.db = db;
	}

	public boolean isEnabled() {
		return db.isEnabled();
	}

	public Optional<SettingsRow> findSettings(UUID branchId) {
		return db.one(db.service(), SettingsRow.class, """
				select branch_id, is_enabled, phones, sms_flash, voice_call, on_urgent_callback, on_crisis
				from urgent_alert_settings where branch_id = ?
				""", branchId);
	}

	public void saveSettings(Map<String, Object> columns) {
		db.upsert(db.service(), "urgent_alert_settings", "branch_id", columns);
	}

	/** Thông tin góp ý để soạn tin cảnh báo. SĐT khách chỉ trả khi khách đã đồng ý liên hệ. */
	public Optional<FeedbackInfo> findFeedback(UUID feedbackId) {
		return db.one(db.service(), FeedbackInfo.class, """
				select f.id, f.business_id, f.branch_id, br.name as branch_name,
				       case when f.consent_at is not null then f.customer_phone end as customer_phone,
				       coalesce(f.comment_text, f.content_text, f.transcript_text) as comment,
				       f.is_urgent_callback, r.star_rating, s.table_or_area_code,
				       coalesce(f.submitted_at, f.created_at) as submitted_at
				from feedbacks f
				join branches br on br.id = f.branch_id
				left join survey_responses r on r.id = f.response_id
				left join survey_sessions s on s.id = r.session_id
				where f.id = ?
				""", feedbackId);
	}

	public void insertNotification(Map<String, Object> values) {
		db.insert(db.service(), "notifications", values);
	}

	/**
	 * Cảnh báo khẩn của chi nhánh: góp ý khách yêu cầu gọi lại, hoặc góp ý đã phát cảnh báo khẩn (vượt ngưỡng
	 * khủng hoảng). Kèm số lần gửi thành công / lỗi và thời điểm xác nhận đã xử lý.
	 */
	public List<AlertRow> findAlerts(UUID branchId, Instant since, boolean openOnly, int limit) {
		return db.list(db.service(), AlertRow.class, """
				select * from (
				  select f.id as feedback_id,
				         case when f.consent_at is not null then f.customer_phone end as customer_phone,
				         coalesce(f.comment_text, f.content_text, f.transcript_text) as comment,
				         f.is_urgent_callback, r.star_rating, s.table_or_area_code,
				         coalesce(f.submitted_at, f.created_at) as submitted_at,
				         (select count(*) from notifications n
				          where n.feedback_id = f.id and n.type like 'URGENT_%' and n.status = 'SENT') as sent_count,
				         (select count(*) from notifications n
				          where n.feedback_id = f.id and n.type like 'URGENT_%' and n.status = 'FAILED') as failed_count,
				         (select string_agg(distinct n.error_message, '; ') from notifications n
				          where n.feedback_id = f.id and n.type like 'URGENT_%' and n.status = 'FAILED') as errors,
				         (select max(n.read_at) from notifications n
				          where n.feedback_id = f.id and n.type = 'URGENT_ACK') as acknowledged_at,
				         (select u.full_name from notifications n join users u on u.id = n.user_id
				          where n.feedback_id = f.id and n.type = 'URGENT_ACK' order by n.created_at desc limit 1)
				             as acknowledged_by,
				         exists (select 1 from notifications n
				                 where n.feedback_id = f.id and n.type like 'URGENT_%' and n.content like '%KHỦNG HOẢNG%')
				             as crisis
				  from feedbacks f
				  left join survey_responses r on r.id = f.response_id
				  left join survey_sessions s on s.id = r.session_id
				  where f.branch_id = ? and coalesce(f.submitted_at, f.created_at) >= ?
				    and (f.is_urgent_callback = true or exists (
				         select 1 from notifications n where n.feedback_id = f.id and n.type like 'URGENT_%'))
				) x
				where (? = false or x.acknowledged_at is null)
				order by x.submitted_at desc
				limit ?
				""", branchId, since, openOnly, limit);
	}

	public boolean feedbackInBranch(UUID feedbackId, UUID branchId) {
		return db.one(db.service(), IdRow.class, "select id from feedbacks where id = ? and branch_id = ?", feedbackId,
				branchId).isPresent();
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record SettingsRow(@JsonProperty("branch_id") UUID branchId, @JsonProperty("is_enabled") boolean enabled,
			List<String> phones, @JsonProperty("sms_flash") boolean smsFlash,
			@JsonProperty("voice_call") boolean voiceCall, @JsonProperty("on_urgent_callback") boolean onUrgentCallback,
			@JsonProperty("on_crisis") boolean onCrisis) {
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record FeedbackInfo(UUID id, @JsonProperty("business_id") UUID businessId,
			@JsonProperty("branch_id") UUID branchId, @JsonProperty("branch_name") String branchName,
			@JsonProperty("customer_phone") String customerPhone, String comment,
			@JsonProperty("is_urgent_callback") boolean urgentCallback, @JsonProperty("star_rating") Integer starRating,
			@JsonProperty("table_or_area_code") String tableCode, @JsonProperty("submitted_at") Instant submittedAt) {
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record AlertRow(@JsonProperty("feedback_id") UUID feedbackId,
			@JsonProperty("customer_phone") String customerPhone, String comment,
			@JsonProperty("is_urgent_callback") boolean urgentCallback, @JsonProperty("star_rating") Integer starRating,
			@JsonProperty("table_or_area_code") String tableCode, @JsonProperty("submitted_at") Instant submittedAt,
			@JsonProperty("sent_count") long sentCount, @JsonProperty("failed_count") long failedCount, String errors,
			@JsonProperty("acknowledged_at") Instant acknowledgedAt,
			@JsonProperty("acknowledged_by") String acknowledgedBy, boolean crisis) {
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record IdRow(UUID id) {
	}

}
