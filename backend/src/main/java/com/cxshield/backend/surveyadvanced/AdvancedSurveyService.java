package com.cxshield.backend.surveyadvanced;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.temporal.WeekFields;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import com.cxshield.backend.account.AccountRepository;
import com.cxshield.backend.common.ApiException;
import com.cxshield.backend.repository.SurveySessionRepository;
import com.cxshield.backend.surveyadvanced.AdvancedSurveyRepository.AbTestRow;
import com.cxshield.backend.surveyadvanced.AdvancedSurveyRepository.AnswerRow;
import com.cxshield.backend.surveyadvanced.AdvancedSurveyRepository.NpsRow;
import com.cxshield.backend.surveyadvanced.AdvancedSurveyRepository.QuestionRow;
import com.cxshield.backend.surveyadvanced.AdvancedSurveyRepository.SessionRow;
import com.cxshield.backend.surveyadvanced.AdvancedSurveyRepository.TemplateRow;
import com.cxshield.backend.surveyadvanced.AdvancedSurveyRepository.VariantRow;
import com.cxshield.backend.surveyadvanced.dto.AdvancedSurveyDtos.AbTestMetricsResponse;
import com.cxshield.backend.surveyadvanced.dto.AdvancedSurveyDtos.AbTestResponse;
import com.cxshield.backend.surveyadvanced.dto.AdvancedSurveyDtos.AssignVariantRequest;
import com.cxshield.backend.surveyadvanced.dto.AdvancedSurveyDtos.CreateAbTestRequest;
import com.cxshield.backend.surveyadvanced.dto.AdvancedSurveyDtos.CreateQuestionRequest;
import com.cxshield.backend.surveyadvanced.dto.AdvancedSurveyDtos.CreateTemplateRequest;
import com.cxshield.backend.surveyadvanced.dto.AdvancedSurveyDtos.CreateVariantRequest;
import com.cxshield.backend.surveyadvanced.dto.AdvancedSurveyDtos.NpsAnalyticsResponse;
import com.cxshield.backend.surveyadvanced.dto.AdvancedSurveyDtos.NpsBreakdown;
import com.cxshield.backend.surveyadvanced.dto.AdvancedSurveyDtos.NpsGroupCount;
import com.cxshield.backend.surveyadvanced.dto.AdvancedSurveyDtos.NpsResponse;
import com.cxshield.backend.surveyadvanced.dto.AdvancedSurveyDtos.NpsSummary;
import com.cxshield.backend.surveyadvanced.dto.AdvancedSurveyDtos.QuestionResponse;
import com.cxshield.backend.surveyadvanced.dto.AdvancedSurveyDtos.SubmitAnswerRequest;
import com.cxshield.backend.surveyadvanced.dto.AdvancedSurveyDtos.SubmitNpsRequest;
import com.cxshield.backend.surveyadvanced.dto.AdvancedSurveyDtos.TemplateDetailResponse;
import com.cxshield.backend.surveyadvanced.dto.AdvancedSurveyDtos.TemplateResponse;
import com.cxshield.backend.surveyadvanced.dto.AdvancedSurveyDtos.UpdateQuestionRequest;
import com.cxshield.backend.surveyadvanced.dto.AdvancedSurveyDtos.UpdateTemplateRequest;
import com.cxshield.backend.surveyadvanced.dto.AdvancedSurveyDtos.VariantMetricsResponse;
import com.cxshield.backend.surveyadvanced.dto.AdvancedSurveyDtos.VariantResponse;

/** EPIC 33: trình tạo khảo sát, NPS và A/B test. */
@Service
public class AdvancedSurveyService {

	private final AdvancedSurveyRepository repository;
	private final AccountRepository accountRepository;
	private final SurveySessionRepository sessionRepository;
	private final Clock clock;

	@Autowired
	public AdvancedSurveyService(AdvancedSurveyRepository repository, AccountRepository accountRepository,
			SurveySessionRepository sessionRepository) {
		this(repository, accountRepository, sessionRepository, Clock.systemUTC());
	}

	AdvancedSurveyService(AdvancedSurveyRepository repository, AccountRepository accountRepository,
			SurveySessionRepository sessionRepository, Clock clock) {
		this.repository = repository;
		this.accountRepository = accountRepository;
		this.sessionRepository = sessionRepository;
		this.clock = clock;
	}

	// ---- E33.1: Survey builder ----

	public List<TemplateResponse> listTemplates(String token, UUID userId, UUID businessId) {
		requireMember(token, userId, businessId);
		return repository.findTemplates(businessId, true).stream().map(this::toTemplateDto).toList();
	}

	public TemplateResponse createTemplate(String token, UUID userId, UUID businessId, CreateTemplateRequest request) {
		requireOwner(token, userId, businessId);
		if (repository.findTemplates(businessId, false).stream().anyMatch(t -> request.name().equals(t.name()))) {
			throw ApiException.badRequest("TEMPLATE_EXISTS", "Tên mẫu khảo sát này đã tồn tại.");
		}
		OffsetDateTime now = OffsetDateTime.now(clock);
		TemplateRow row = repository.insertTemplate(new TemplateRow(UUID.randomUUID(), businessId, request.name(),
				request.displayName(), request.description(), request.industry(), false, true));
		return toTemplateDto(row);
	}

	public TemplateResponse updateTemplate(String token, UUID userId, UUID businessId, UUID templateId,
			UpdateTemplateRequest request) {
		requireOwner(token, userId, businessId);
		TemplateRow row = repository.findTemplate(templateId)
			.orElseThrow(() -> ApiException.notFound("TEMPLATE_NOT_FOUND", "Không tìm thấy mẫu khảo sát."));
		if (row.isSystem() || !businessId.equals(row.businessId())) {
			throw ApiException.badRequest("TEMPLATE_READONLY", "Mẫu hệ thống hoặc mẫu của cơ sở khác không thể sửa.");
		}
		repository.updateTemplate(templateId, request.displayName(), request.description(), request.active());
		return toTemplateDto(repository.findTemplate(templateId).orElse(row));
	}

	public TemplateDetailResponse getTemplateDetail(UUID templateId) {
		TemplateRow row = repository.findTemplate(templateId)
			.orElseThrow(() -> ApiException.notFound("TEMPLATE_NOT_FOUND", "Không tìm thấy mẫu khảo sát."));
		List<QuestionResponse> questions = repository.findQuestions(templateId)
			.stream()
			.filter(QuestionRow::active)
			.map(this::toQuestionDto)
			.toList();
		return new TemplateDetailResponse(toTemplateDto(row), questions);
	}

	public QuestionResponse addQuestion(String token, UUID userId, UUID businessId, UUID templateId,
			CreateQuestionRequest request) {
		requireOwner(token, userId, businessId);
		TemplateRow template = repository.findTemplate(templateId)
			.orElseThrow(() -> ApiException.notFound("TEMPLATE_NOT_FOUND", "Không tìm thấy mẫu khảo sát."));
		if (template.isSystem() || !businessId.equals(template.businessId())) {
			throw ApiException.badRequest("TEMPLATE_READONLY", "Chỉ sửa được mẫu do chính cơ sở tạo.");
		}
		List<String> options = request.options() == null ? List.of() : request.options();
		if (options.size() > 20) {
			throw ApiException.badRequest("TOO_MANY_OPTIONS", "Mỗi câu hỏi tối đa 20 lựa chọn.");
		}
		int position = repository.findQuestions(templateId).size() + 1;
		QuestionRow row = repository.insertQuestion(new QuestionRow(UUID.randomUUID(), templateId, position,
				request.type().toUpperCase(Locale.ROOT), request.name(), request.label(), options, request.required(),
				request.logic(), request.minValue(), request.maxValue(), true));
		return toQuestionDto(row);
	}

	public QuestionResponse updateQuestion(String token, UUID userId, UUID businessId, UUID questionId,
			UpdateQuestionRequest request) {
		requireOwner(token, userId, businessId);
		QuestionRow old = repository.findQuestion(questionId)
			.orElseThrow(() -> ApiException.notFound("QUESTION_NOT_FOUND", "Không tìm thấy câu hỏi."));
		requireOwnTemplate(businessId, old.templateId());
		repository.updateQuestion(questionId, request.name(), request.label(), request.options(), request.required(),
				request.logic(), request.minValue(), request.maxValue(), request.active());
		return toQuestionDto(repository.findQuestion(questionId).orElse(old));
	}

	public void submitAnswer(SubmitAnswerRequest request) {
		requireSession(request.sessionId());
		QuestionRow question = repository.findQuestion(request.questionId())
			.orElseThrow(() -> ApiException.notFound("QUESTION_NOT_FOUND", "Không tìm thấy câu hỏi."));
		if (!question.active()) {
			throw ApiException.badRequest("QUESTION_INACTIVE", "Câu hỏi này đã bị vô hiệu hóa.");
		}
		if (question.required() && isBlankAnswer(request)) {
			throw ApiException.badRequest("ANSWER_REQUIRED", "Câu hỏi này bắt buộc trả lời.");
		}
		repository.insertAnswer(new AnswerRow(UUID.randomUUID(), request.sessionId(), request.questionId(),
				request.answerText(), request.valueNumber(),
				request.valueOptions() == null ? List.of() : request.valueOptions()));
	}

	// ---- E33.2: NPS ----

	public NpsResponse submitNps(SubmitNpsRequest request) {
		requireSession(request.sessionId());
		String group = npsGroup(request.score());
		OffsetDateTime now = OffsetDateTime.now(clock);
		NpsRow row = new NpsRow(UUID.randomUUID(), request.sessionId(), request.businessId(), request.branchId(),
				request.score(), group, now);
		repository.insertNps(row);
		return toNpsDto(row);
	}

	public NpsAnalyticsResponse getNpsAnalytics(String token, UUID userId, UUID businessId, String from, String to,
			String groupBy) {
		requireMember(token, userId, businessId);
		OffsetDateTime start = from == null ? OffsetDateTime.now(clock).minusMonths(3) : OffsetDateTime.parse(from);
		OffsetDateTime end = to == null ? OffsetDateTime.now(clock) : OffsetDateTime.parse(to);
		List<NpsRow> rows = repository.findNps(businessId, start, end);
		NpsSummary overall = summarize(rows);

		Map<String, List<NpsRow>> buckets = new LinkedHashMap<>();
		String dimension = groupBy == null ? "BRANCH" : groupBy.toUpperCase(Locale.ROOT);
		for (NpsRow row : rows) {
			String key;
			if ("PERIOD".equals(dimension)) {
				key = row.respondedAt().atZoneSameInstant(ZoneOffset.UTC).toLocalDate().toString().substring(0, 7);
			}
			else if ("WEEK".equals(dimension)) {
				var week = WeekFields.ISO;
				var date = row.respondedAt().atZoneSameInstant(ZoneOffset.UTC).toLocalDate();
				key = date.get(week.weekBasedYear()) + "-W" + date.get(week.weekOfWeekBasedYear());
			}
			else {
				key = row.branchId() == null ? "UNKNOWN" : row.branchId().toString();
			}
			buckets.computeIfAbsent(key, k -> new ArrayList<>()).add(row);
		}
		List<NpsBreakdown> breakdowns = buckets.entrySet()
			.stream()
			.map(e -> new NpsBreakdown(e.getKey(), e.getValue().size(), summarize(e.getValue()).score()))
			.toList();
		return new NpsAnalyticsResponse(overall, breakdowns);
	}

	// ---- E33.3: A/B test ----

	public AbTestResponse createAbTest(String token, UUID userId, UUID businessId, CreateAbTestRequest request) {
		requireOwner(token, userId, businessId);
		AbTestRow row = repository.insertAbTest(
				new AbTestRow(UUID.randomUUID(), businessId, request.name(), "DRAFT",
						OffsetDateTime.now(clock), null, null));
		return toAbTestDto(row);
	}

	public List<AbTestResponse> listAbTests(String token, UUID userId, UUID businessId) {
		requireMember(token, userId, businessId);
		return repository.findAbTests(businessId).stream().map(this::toAbTestDto).toList();
	}

	public AbTestResponse setAbTestStatus(String token, UUID userId, UUID businessId, UUID testId, String status) {
		requireOwner(token, userId, businessId);
		AbTestRow row = repository.findAbTest(testId)
			.orElseThrow(() -> ApiException.notFound("AB_TEST_NOT_FOUND", "Không tìm thấy bài A/B test."));
		if (!businessId.equals(row.businessId())) {
			throw ApiException.notFound("AB_TEST_NOT_FOUND", "Không tìm thấy bài A/B test.");
		}
		String next = status == null ? "RUNNING" : status.toUpperCase(Locale.ROOT);
		if (!List.of("DRAFT", "RUNNING", "ENDED").contains(next)) {
			throw ApiException.badRequest("INVALID_STATUS", "Trạng thái không hợp lệ.");
		}
		repository.updateAbTestStatus(testId, next, OffsetDateTime.now(clock));
		return toAbTestDto(repository.findAbTest(testId).orElse(row));
	}

	public VariantResponse addVariant(String token, UUID userId, UUID businessId, UUID testId,
			CreateVariantRequest request) {
		requireOwner(token, userId, businessId);
		AbTestRow test = repository.findAbTest(testId)
			.orElseThrow(() -> ApiException.notFound("AB_TEST_NOT_FOUND", "Không tìm thấy bài A/B test."));
		if (!businessId.equals(test.businessId())) {
			throw ApiException.notFound("AB_TEST_NOT_FOUND", "Không tìm thấy bài A/B test.");
		}
		VariantRow row = repository.insertVariant(new VariantRow(UUID.randomUUID(), testId, request.label(),
				request.name(), request.title(), request.description(), request.trafficPercent()));
		return toVariantDto(row);
	}

	public List<VariantResponse> listVariants(UUID testId) {
		return repository.findVariants(testId).stream().map(this::toVariantDto).toList();
	}

	/** Chọn biến thể theo traffic_percent; dùng khi khách mở phễu. */
	public VariantResponse chooseVariant(UUID testId) {
		AbTestRow test = repository.findAbTest(testId)
			.orElseThrow(() -> ApiException.notFound("AB_TEST_NOT_FOUND", "Không tìm thấy bài A/B test."));
		if (!"RUNNING".equals(test.status())) {
			throw ApiException.badRequest("AB_TEST_NOT_RUNNING", "Bài A/B test chưa chạy.");
		}
		List<VariantRow> variants = repository.findVariants(testId);
		if (variants.isEmpty()) {
			throw ApiException.badRequest("NO_VARIANT", "Bài A/B test chưa có phiên bản nào.");
		}
		int total = variants.stream().mapToInt(VariantRow::trafficPercent).sum();
		if (total <= 0) {
			return toVariantDto(variants.get(0));
		}
		int ticket = (int) (Math.random() * total);
		int cursor = 0;
		for (VariantRow variant : variants) {
			cursor += variant.trafficPercent();
			if (ticket < cursor) {
				return toVariantDto(variant);
			}
		}
		return toVariantDto(variants.get(variants.size() - 1));
	}

	public void assignVariant(AssignVariantRequest request) {
		requireSession(request.sessionId());
		VariantRow variant = repository.findVariant(request.variantId())
			.orElseThrow(() -> ApiException.notFound("VARIANT_NOT_FOUND", "Không tìm thấy phiên bản A/B test."));
		repository.assignVariant(request.sessionId(), variant.id());
	}

	public AbTestMetricsResponse getAbTestMetrics(String token, UUID userId, UUID businessId, UUID testId) {
		requireMember(token, userId, businessId);
		AbTestRow test = repository.findAbTest(testId)
			.orElseThrow(() -> ApiException.notFound("AB_TEST_NOT_FOUND", "Không tìm thấy bài A/B test."));
		if (!businessId.equals(test.businessId())) {
			throw ApiException.notFound("AB_TEST_NOT_FOUND", "Không tìm thấy bài A/B test.");
		}
		Map<UUID, Long> sessionsByVariant = repository.findSessionsByVariant(testId)
			.stream()
			.collect(Collectors.groupingBy(SessionRow::variantId, Collectors.counting()));
		List<VariantMetricsResponse> metrics = repository.findVariants(testId).stream().map(variant -> {
			long sessions = sessionsByVariant.getOrDefault(variant.id(), 0L);
			long responses = repository.findSessionsByVariant(testId)
				.stream()
				.filter(s -> variant.id().equals(s.variantId()) && repository.countAnswersBySession(s.id()) > 0)
				.count();
			double rate = sessions == 0 ? 0 : Math.round(responses * 10000.0 / sessions) / 100.0;
			return new VariantMetricsResponse(variant.id(), variant.label(), sessions, responses, rate);
		}).toList();
		return new AbTestMetricsResponse(testId, metrics);
	}

	// ---- Helpers ----

	private void requireMember(String token, UUID userId, UUID businessId) {
		boolean member = accountRepository.findActiveMemberships(token, userId)
			.stream()
			.anyMatch(m -> businessId.equals(m.businessId()));
		if (!member) {
			throw ApiException.notFound("BUSINESS_NOT_FOUND", "Không tìm thấy cơ sở.");
		}
	}

	private void requireOwner(String token, UUID userId, UUID businessId) {
		boolean owner = accountRepository.findActiveMemberships(token, userId)
			.stream()
			.anyMatch(m -> businessId.equals(m.businessId()) && "OWNER".equalsIgnoreCase(m.roleName()));
		if (!owner) {
			throw new ApiException(org.springframework.http.HttpStatus.FORBIDDEN, "FORBIDDEN",
					"Chỉ chủ cơ sở mới được thay đổi cấu hình khảo sát.");
		}
	}

	private void requireOwnTemplate(UUID businessId, UUID templateId) {
		TemplateRow template = repository.findTemplate(templateId)
			.orElseThrow(() -> ApiException.notFound("TEMPLATE_NOT_FOUND", "Không tìm thấy mẫu khảo sát."));
		if (template.isSystem() || !businessId.equals(template.businessId())) {
			throw ApiException.badRequest("TEMPLATE_READONLY", "Chỉ sửa được mẫu do chính cơ sở tạo.");
		}
	}

	private void requireSession(UUID sessionId) {
		if (sessionRepository.findById(sessionId).isEmpty()) {
			throw ApiException.notFound("SESSION_NOT_FOUND", "Không tìm thấy phiên khảo sát.");
		}
	}

	private static boolean isBlankAnswer(SubmitAnswerRequest request) {
		return (request.answerText() == null || request.answerText().isBlank()) && request.valueNumber() == null
				&& (request.valueOptions() == null || request.valueOptions().isEmpty());
	}

	static String npsGroup(int score) {
		if (score >= 9) {
			return "PROMOTER";
		}
		if (score >= 7) {
			return "PASSIVE";
		}
		return "DETRACTOR";
	}

	private static NpsSummary summarize(List<NpsRow> rows) {
		long promoters = rows.stream().filter(r -> "PROMOTER".equals(r.group())).count();
		long passives = rows.stream().filter(r -> "PASSIVE".equals(r.group())).count();
		long detractors = rows.stream().filter(r -> "DETRACTOR".equals(r.group())).count();
		long total = rows.size();
		double score = total == 0 ? 0 : Math.round(((promoters - detractors) * 10000.0 / total)) / 100.0;
		List<NpsGroupCount> groups = List.of(new NpsGroupCount("PROMOTER", promoters),
				new NpsGroupCount("PASSIVE", passives), new NpsGroupCount("DETRACTOR", detractors));
		return new NpsSummary(total, promoters, passives, detractors, score, groups);
	}

	private TemplateResponse toTemplateDto(TemplateRow row) {
		return new TemplateResponse(row.id(), row.businessId(), row.name(), row.displayName(), row.description(),
				row.industry(), row.isSystem(), row.active());
	}

	private QuestionResponse toQuestionDto(QuestionRow row) {
		return new QuestionResponse(row.id(), row.templateId(), row.position(), row.type(), row.name(), row.label(),
				row.options(), row.required(), row.logic(), row.minValue(), row.maxValue(), row.active());
	}

	private NpsResponse toNpsDto(NpsRow row) {
		return new NpsResponse(row.id(), row.sessionId(), row.businessId(), row.branchId(), row.score(), row.group(),
				row.respondedAt());
	}

	private AbTestResponse toAbTestDto(AbTestRow row) {
		return new AbTestResponse(row.id(), row.businessId(), row.name(), row.status());
	}

	private VariantResponse toVariantDto(VariantRow row) {
		return new VariantResponse(row.id(), row.testId(), row.label(), row.name(), row.title(), row.description(),
				row.trafficPercent());
	}
}
