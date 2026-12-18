package com.cxshield.backend.ai;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import com.cxshield.backend.account.AccountRepository;
import com.cxshield.backend.account.AccountRepository.MembershipRow;
import com.cxshield.backend.account.AccountRepository.RoleRef;
import com.cxshield.backend.ai.AiGateway.AiException;
import com.cxshield.backend.ai.FeedbackTopicAiRepository.ClosedComplaintRow;
import com.cxshield.backend.ai.FeedbackTopicAiRepository.Counts;
import com.cxshield.backend.ai.FeedbackTopicAiRepository.FeedbackRow;
import com.cxshield.backend.ai.FeedbackTopicAiRepository.ReportRow;
import com.cxshield.backend.ai.FeedbackTopicAiRepository.TopicCount;
import com.cxshield.backend.ai.FeedbackTopicAiRepository.TopicRow;
import com.cxshield.backend.ai.FeedbackTopicAiService.AnalyzeResult;
import com.cxshield.backend.ai.FeedbackTopicAiService.Overview;
import com.cxshield.backend.ai.FeedbackTopicAiService.Report;
import com.cxshield.backend.ai.FeedbackTopicAiService.RootCause;
import com.cxshield.backend.ai.FeedbackTopicAiService.RootCauseAnalysis;
import com.cxshield.backend.ai.FeedbackTopicAiService.TopicAssignment;
import com.cxshield.backend.ai.FeedbackTopicAiService.TopicClassification;
import com.cxshield.backend.common.ApiException;
import com.cxshield.backend.common.BranchAccessGuard;

class FeedbackTopicAiServiceTest {

	private static final String TOKEN = "t";
	private final UUID userId = UUID.randomUUID();
	private final UUID businessId = UUID.randomUUID();
	private final UUID slow = UUID.randomUUID();
	private final UUID staff = UUID.randomUUID();
	private final UUID other = UUID.randomUUID();
	private final UUID f1 = UUID.randomUUID();
	private final UUID f2 = UUID.randomUUID();

	private AccountRepository accounts;
	private FeedbackTopicAiRepository repository;
	private AiGateway ai;
	private FeedbackTopicAiService service;

	@BeforeEach
	void setUp() {
		accounts = mock(AccountRepository.class);
		repository = mock(FeedbackTopicAiRepository.class);
		ai = mock(AiGateway.class);
		when(ai.model()).thenReturn("claude-opus-5-5");
		when(ai.configured()).thenReturn(true);
		service = new FeedbackTopicAiService(new BranchAccessGuard(accounts), repository, ai,
				Clock.fixed(Instant.parse("2026-12-17T03:00:00Z"), ZoneOffset.UTC));
		role("OWNER");
		when(repository.findTopics(businessId)).thenReturn(List.of(new TopicRow(slow, "Phục vụ chậm", true),
				new TopicRow(staff, "Thái độ nhân viên", true), new TopicRow(other, "Khác", true)));
		when(repository.counts(any(), any(), any(), any())).thenReturn(new Counts(5, 2));
	}

	private void role(String role) {
		when(accounts.findActiveMemberships(TOKEN, userId))
			.thenReturn(List.of(new MembershipRow(UUID.randomUUID(), businessId, "ACTIVE", new RoleRef(role), null)));
	}

	@Test
	void firstUseSeedsDefaultTopics() {
		List<TopicRow> store = new ArrayList<>();
		when(repository.findTopics(businessId)).thenAnswer(inv -> List.copyOf(store));
		when(repository.insertTopic(eq(businessId), anyString())).thenAnswer(inv -> {
			TopicRow row = new TopicRow(UUID.randomUUID(), inv.getArgument(1), true);
			store.add(row);
			return Optional.of(row);
		});

		assertThat(service.topics(TOKEN, userId, businessId)).hasSize(7)
			.extracting(FeedbackTopicAiService.Topic::name)
			.contains("Phục vụ chậm", "Vệ sinh", "Khác");
	}

	@Test
	void analyzeMapsAiTopicsToIdsAndUnknownNamesToOther() {
		when(repository.findUnlabeled(eq(businessId), any(), any(), any(), anyInt())).thenReturn(List.of(
				new FeedbackRow(f1, "Chờ món 40 phút, nhân viên cau có", 1, "Q1"),
				new FeedbackRow(f2, "Wifi yếu", 3, "Q1")));
		when(ai.structured(anyString(), anyString(), eq(TopicClassification.class), anyLong()))
			.thenReturn(new TopicClassification(List.of(
					new TopicAssignment(1, List.of("phục vụ chậm", "Thái độ nhân viên"), 0.92),
					new TopicAssignment(2, List.of("Mạng internet"), 1.4),
					new TopicAssignment(9, List.of("Khác"), 0.5))));

		AnalyzeResult result = service.analyze(TOKEN, userId, businessId, null, null, null);

		assertThat(result.analyzed()).isEqualTo(2);
		assertThat(result.labeled()).isEqualTo(2);
		assertThat(result.remaining()).isEqualTo(3);
		verify(repository).replaceLinks(f1, List.of(slow, staff), "AI", 0.92, false);
		verify(repository).replaceLinks(f2, List.of(other), "AI", 1.0, false);
		ArgumentCaptor<String> prompt = ArgumentCaptor.forClass(String.class);
		verify(ai).structured(anyString(), prompt.capture(), eq(TopicClassification.class), anyLong());
		assertThat(prompt.getValue()).contains("- Phục vụ chậm").contains("1. [1 sao] Chờ món 40 phút")
			.contains("<feedbacks>");
	}

	@Test
	void analyzeWithNothingNewDoesNotCallAi() {
		when(repository.findUnlabeled(any(), any(), any(), any(), anyInt())).thenReturn(List.of());

		AnalyzeResult result = service.analyze(TOKEN, userId, businessId, null, null, null);

		assertThat(result.analyzed()).isZero();
		verify(ai, never()).structured(anyString(), anyString(), any(), anyLong());
	}

	@Test
	void missingKeyBecomes503WithClearMessage() {
		when(repository.findUnlabeled(any(), any(), any(), any(), anyInt()))
			.thenReturn(List.of(new FeedbackRow(f1, "Dơ", 1, "Q1")));
		when(ai.structured(anyString(), anyString(), any(), anyLong()))
			.thenThrow(new AiException("AI_NOT_CONFIGURED", "Chưa cấu hình khoá AI (ANTHROPIC_API_KEY)"));

		assertThatThrownBy(() -> service.analyze(TOKEN, userId, businessId, null, null, null))
			.isInstanceOf(ApiException.class)
			.hasMessageContaining("ANTHROPIC_API_KEY");
		verify(repository, never()).replaceLinks(any(), any(), anyString(), anyDouble(), anyBoolean());
	}

	@Test
	void overviewSortsTopicsAndComparesWithPreviousPeriod() {
		when(repository.topicCounts(eq(businessId), any(), eq(Instant.parse("2026-11-17T17:00:00Z")), any()))
			.thenReturn(List.of(new TopicCount(slow, 4, 1), new TopicCount(staff, 1, 0)));
		when(repository.topicCounts(eq(businessId), any(), eq(Instant.parse("2026-10-18T17:00:00Z")), any()))
			.thenReturn(List.of(new TopicCount(slow, 2, 0)));
		when(repository.counts(any(), any(), any(), any())).thenReturn(new Counts(8, 5));

		Overview o = service.overview(TOKEN, userId, businessId, null, null, null);

		assertThat(o.unlabeledCount()).isEqualTo(3);
		assertThat(o.topics().get(0).name()).isEqualTo("Phục vụ chậm");
		assertThat(o.topics().get(0).share()).isEqualTo(80.0);
		assertThat(o.topics().get(0).change()).isEqualTo(100.0);
		assertThat(o.topics().get(1).change()).isNull();
		assertThat(o.aiConfigured()).isTrue();
	}

	@Test
	void manualEditValidatesTopicsAndMarksManual() {
		when(repository.feedbackBelongs(businessId, f1)).thenReturn(true);

		assertThatThrownBy(() -> service.setFeedbackTopics(TOKEN, userId, businessId, f1, List.of(UUID.randomUUID())))
			.isInstanceOf(ApiException.class).hasMessageContaining("không thuộc");
		service.setFeedbackTopics(TOKEN, userId, businessId, f1, List.of(staff, staff));

		verify(repository).replaceLinks(f1, List.of(staff), "MANUAL", 1.0, true);
		assertThatThrownBy(() -> service.setFeedbackTopics(TOKEN, userId, businessId, f2, List.of()))
			.isInstanceOf(ApiException.class).hasMessageContaining("Không tìm thấy");
	}

	@Test
	void rootCauseReportStoresAiSummaryForPreviousMonthByDefault() {
		when(repository.findClosedComplaints(eq(businessId), eq(Instant.parse("2026-10-31T17:00:00Z")),
				eq(Instant.parse("2026-11-30T17:00:00Z")), anyInt()))
			.thenReturn(List.of(new ClosedComplaintRow("Chờ lâu", 1, "Q1", "Thiếu bếp ca tối", Instant.now(), "Phục vụ chậm"),
					new ClosedComplaintRow("Chờ 30p", 2, "Q1", null, Instant.now(), "Phục vụ chậm")));
		when(ai.structured(anyString(), anyString(), eq(RootCauseAnalysis.class), anyLong()))
			.thenReturn(new RootCauseAnalysis("Ca tối thiếu bếp.",
					List.of(new RootCause("Phục vụ chậm", "Thiếu nhân sự bếp ca tối", 2, "Thêm 1 bếp phụ ca 18–21h")),
					"high"));
		when(repository.insertReport(org.mockito.ArgumentMatchers.anyMap())).thenAnswer(inv -> {
			Map<String, Object> c = inv.getArgument(0);
			@SuppressWarnings("unchecked")
			Map<String, Object> details = (Map<String, Object>) c.get("details");
			return Optional.of(new ReportRow(UUID.randomUUID(), (String) c.get("type"), (String) c.get("period"),
					(String) c.get("summary"), details, (String) c.get("confidence"), null, Instant.now()));
		});

		Report report = service.rootCauseReport(TOKEN, userId, businessId, null);

		assertThat(report.period()).isEqualTo("2026-11");
		assertThat(report.summary()).isEqualTo("Ca tối thiếu bếp.");
		// Ít hơn 5 khiếu nại thì luôn LOW dù AI tự tin.
		assertThat(report.confidence()).isEqualTo("LOW");
		assertThat(report.details()).containsEntry("complaintCount", 2);
		ArgumentCaptor<String> prompt = ArgumentCaptor.forClass(String.class);
		verify(ai).structured(anyString(), prompt.capture(), eq(RootCauseAnalysis.class), anyLong());
		assertThat(prompt.getValue()).contains("Xử lý: Thiếu bếp ca tối").contains("chủ đề: Phục vụ chậm");
	}

	@Test
	void rootCauseValidatesMonthAndData() {
		assertThatThrownBy(() -> service.rootCauseReport(TOKEN, userId, businessId, "11/2026"))
			.isInstanceOf(ApiException.class).hasMessageContaining("YYYY-MM");
		assertThatThrownBy(() -> service.rootCauseReport(TOKEN, userId, businessId, "2027-01"))
			.isInstanceOf(ApiException.class).hasMessageContaining("chưa tới");
		when(repository.findClosedComplaints(any(), any(), any(), anyInt())).thenReturn(List.of());
		assertThatThrownBy(() -> service.rootCauseReport(TOKEN, userId, businessId, "2026-10"))
			.isInstanceOf(ApiException.class).hasMessageContaining("chưa có khiếu nại");
		verify(ai, never()).structured(anyString(), anyString(), any(), anyLong());
	}

	@Test
	void staffCannotUseAiAssistant() {
		role("CASHIER");

		assertThatThrownBy(() -> service.topics(TOKEN, userId, businessId))
			.isInstanceOf(ApiException.class).hasMessageContaining("Chỉ Chủ cơ sở");
		verify(repository, times(0)).findTopics(any());
	}

	@Test
	void topicNameValidation() {
		assertThatThrownBy(() -> service.createTopic(TOKEN, userId, businessId, "  "))
			.isInstanceOf(ApiException.class);
		assertThatThrownBy(() -> service.createTopic(TOKEN, userId, businessId, "thái độ  NHÂN viên"))
			.isInstanceOf(ApiException.class).hasMessageContaining("Đã có");
	}

}
