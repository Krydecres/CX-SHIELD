package com.cxshield.backend.surveybuilder;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import com.cxshield.backend.account.AccountRepository;
import com.cxshield.backend.account.AccountRepository.MembershipRow;
import com.cxshield.backend.common.ApiException;
import com.cxshield.backend.surveybuilder.SurveyBuilderDtos.AnswerItemRequest;
import com.cxshield.backend.surveybuilder.SurveyBuilderDtos.IndustryPresetDto;
import com.cxshield.backend.surveybuilder.SurveyBuilderDtos.SubmitSurveyFormRequest;
import com.cxshield.backend.surveybuilder.SurveyBuilderDtos.SubmitSurveyFormResponse;
import com.cxshield.backend.surveybuilder.SurveyBuilderDtos.SurveyQuestionDto;
import com.cxshield.backend.surveybuilder.SurveyBuilderDtos.SurveyTemplateDto;
import com.cxshield.backend.surveybuilder.SurveyBuilderDtos.SurveyTemplateListResponse;
import com.cxshield.backend.surveybuilder.SurveyBuilderDtos.UpsertQuestionRequest;
import com.cxshield.backend.surveybuilder.SurveyBuilderDtos.UpsertSurveyTemplateRequest;
import com.cxshield.backend.surveybuilder.SurveyBuilderRepository.AnswerRow;
import com.cxshield.backend.surveybuilder.SurveyBuilderRepository.QuestionRow;
import com.cxshield.backend.surveybuilder.SurveyBuilderRepository.TemplateRow;

/**
 * SCRUM-488 (E34.1 / D6-07 & M6-01): Nghiệp vụ Trình tạo khảo sát nhiều câu hỏi,
 * thư viện mẫu 4 ngành (Nha khoa, Spa, F&B, Khách sạn), điều kiện hiển thị câu hỏi và nộp khảo sát M6-01.
 */
@Service
public class SurveyBuilderService {

	private static final Set<String> VALID_INDUSTRIES = Set.of("DENTAL", "SPA", "FNB", "HOTEL", "CUSTOM");
	private static final Set<String> VALID_QUESTION_TYPES = Set.of(
			SurveyBuilderDtos.TYPE_SINGLE_CHOICE,
			SurveyBuilderDtos.TYPE_MULTI_CHOICE,
			SurveyBuilderDtos.TYPE_RATING_SCALE,
			SurveyBuilderDtos.TYPE_TEXT);
	private static final Set<String> VALID_OPERATORS = Set.of(
			SurveyBuilderDtos.OP_EQUALS,
			SurveyBuilderDtos.OP_CONTAINS,
			SurveyBuilderDtos.OP_LTE,
			SurveyBuilderDtos.OP_GTE);
	private static final Set<String> MANAGER_ROLES = Set.of("OWNER", "BRANCH_MANAGER");
	private static final String DEFAULT_NPS_PROMPT =
			"Bạn sẵn sàng giới thiệu chúng tôi cho bạn bè/người thân ở mức độ nào (0–10)?";

	private final AccountRepository accountRepository;
	private final SurveyBuilderRepository repository;

	public SurveyBuilderService(AccountRepository accountRepository, SurveyBuilderRepository repository) {
		this.accountRepository = accountRepository;
		this.repository = repository;
	}

	public SurveyTemplateListResponse listTemplates(String token, UUID userId, UUID businessId) {
		MembershipRow membership = requireMembership(token, userId, businessId);
		List<SurveyTemplateDto> items = repository.findTemplatesByBusiness(businessId).stream()
				.map(t -> toDto(t, repository.findQuestionsByTemplate(t.id())))
				.toList();
		return new SurveyTemplateListResponse(items, buildIndustryPresets(), canManage(membership));
	}

	public List<IndustryPresetDto> getPresets(String token, UUID userId, UUID businessId) {
		requireMembership(token, userId, businessId);
		return buildIndustryPresets();
	}

	public SurveyTemplateDto createFromPreset(String token, UUID userId, UUID businessId, String industry,
			UUID branchId) {
		requireManager(token, userId, businessId);
		String normIndustry = industry == null ? "" : industry.trim().toUpperCase(Locale.ROOT);
		IndustryPresetDto preset = buildIndustryPresets().stream()
				.filter(p -> p.industry().equals(normIndustry))
				.findFirst()
				.orElseThrow(() -> new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, "INVALID_INDUSTRY",
						"Ngành mẫu không hợp lệ. Chỉ hỗ trợ DENTAL, SPA, FNB, HOTEL."));

		List<UpsertQuestionRequest> qs = preset.questions().stream()
				.map(q -> new UpsertQuestionRequest(
						q.sortOrder(),
						q.questionText(),
						q.questionType(),
						q.options(),
						q.scaleMin(),
						q.scaleMax(),
						q.required(),
						q.conditionQuestionOrder(),
						q.conditionOperator(),
						q.conditionValue()))
				.toList();
		return createTemplate(token, userId, businessId, new UpsertSurveyTemplateRequest(
				branchId,
				preset.title(),
				preset.description(),
				preset.industry(),
				true,
				DEFAULT_NPS_PROMPT,
				true,
				qs));
	}

	public SurveyTemplateDto createTemplate(String token, UUID userId, UUID businessId,
			UpsertSurveyTemplateRequest request) {
		requireManager(token, userId, businessId);
		ValidatedTemplate validated = validateTemplate(request);
		TemplateRow saved = repository.saveTemplateWithQuestions(
				new TemplateRow(
						null,
						businessId,
						validated.branchId(),
						validated.title(),
						validated.description(),
						validated.industry(),
						validated.npsEnabled(),
						validated.npsPrompt(),
						validated.active(),
						0,
						userId,
						null,
						null),
				validated.questions(),
				true);
		return toDto(saved, repository.findQuestionsByTemplate(saved.id()));
	}

	public SurveyTemplateDto updateTemplate(String token, UUID userId, UUID businessId, UUID templateId,
			UpsertSurveyTemplateRequest request) {
		requireManager(token, userId, businessId);
		TemplateRow existing = repository.findTemplateById(templateId)
				.filter(t -> businessId.equals(t.businessId()))
				.orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "TEMPLATE_NOT_FOUND",
						"Không tìm thấy bảng khảo sát."));
		ValidatedTemplate validated = validateTemplate(request);
		TemplateRow saved = repository.saveTemplateWithQuestions(
				new TemplateRow(
						existing.id(),
						businessId,
						validated.branchId(),
						validated.title(),
						validated.description(),
						validated.industry(),
						validated.npsEnabled(),
						validated.npsPrompt(),
						validated.active(),
						existing.responseCount(),
						existing.createdBy(),
						existing.createdAt(),
						Instant.now()),
				validated.questions(),
				false);
		return toDto(saved, repository.findQuestionsByTemplate(saved.id()));
	}

	public void deleteTemplate(String token, UUID userId, UUID businessId, UUID templateId) {
		requireManager(token, userId, businessId);
		if (!repository.deleteTemplate(businessId, templateId)) {
			throw new ApiException(HttpStatus.NOT_FOUND, "TEMPLATE_NOT_FOUND",
					"Không tìm thấy bảng khảo sát để xóa.");
		}
	}

	public SurveyTemplateDto getPublicForm(UUID templateId) {
		TemplateRow template = repository.findTemplateById(templateId)
				.filter(TemplateRow::isActive)
				.orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "SURVEY_FORM_NOT_FOUND",
						"Bảng khảo sát không tồn tại hoặc đã tạm đóng."));
		return toDto(template, repository.findQuestionsByTemplate(templateId));
	}

	public SubmitSurveyFormResponse submitPublicForm(UUID templateId, SubmitSurveyFormRequest request) {
		TemplateRow template = repository.findTemplateById(templateId)
				.filter(TemplateRow::isActive)
				.orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "SURVEY_FORM_NOT_FOUND",
						"Bảng khảo sát không tồn tại hoặc đã tạm đóng."));
		if (request == null) {
			throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, "VALIDATION_ERROR",
					"Thiếu dữ liệu trả lời khảo sát.");
		}

		Integer npsScore = request.npsScore();
		if (template.npsEnabled()) {
			if (npsScore == null || npsScore < 0 || npsScore > 10) {
				throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, "INVALID_NPS_SCORE",
						"Vui lòng chọn điểm NPS từ 0 đến 10.");
			}
		} else if (npsScore != null && (npsScore < 0 || npsScore > 10)) {
			throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, "INVALID_NPS_SCORE",
					"Điểm NPS phải nằm trong khoảng 0 đến 10.");
		}

		List<QuestionRow> questions = repository.findQuestionsByTemplate(templateId);
		Map<Integer, AnswerItemRequest> answerByOrder = new HashMap<>();
		if (request.answers() != null) {
			for (AnswerItemRequest a : request.answers()) {
				if (a.questionOrder() != null) {
					answerByOrder.put(a.questionOrder(), a);
				} else if (a.questionId() != null) {
					questions.stream()
							.filter(q -> a.questionId().equals(q.id()))
							.findFirst()
							.ifPresent(q -> answerByOrder.put(q.sortOrder(), a));
				}
			}
		}

		List<Map<String, Object>> storedAnswers = new ArrayList<>();
		for (QuestionRow q : questions) {
			if (!isQuestionVisible(q, answerByOrder)) {
				continue;
			}
			AnswerItemRequest ans = answerByOrder.get(q.sortOrder());
			Object normalizedValue = extractAnswerValue(q, ans);
			if (normalizedValue == null) {
				if (q.isRequired()) {
					throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, "REQUIRED_QUESTION_MISSING",
							"Vui lòng trả lời câu hỏi bắt buộc: " + q.questionText());
				}
				continue;
			}
			Map<String, Object> record = new LinkedHashMap<>();
			record.put("questionId", q.id().toString());
			record.put("sortOrder", q.sortOrder());
			record.put("questionText", q.questionText());
			record.put("questionType", q.questionType());
			record.put("value", normalizedValue);
			storedAnswers.add(record);
		}

		AnswerRow saved = repository.insertAnswer(new AnswerRow(
				null,
				template.id(),
				template.businessId(),
				request.branchId() != null ? request.branchId() : template.branchId(),
				trimToNull(request.respondentName()),
				trimToNull(request.respondentPhone()),
				npsScore,
				storedAnswers,
				Instant.now()));

		return new SubmitSurveyFormResponse(
				saved.id(),
				template.id(),
				npsScore,
				classifyNps(npsScore),
				storedAnswers.size(),
				saved.submittedAt());
	}

	static boolean isQuestionVisible(QuestionRow q, Map<Integer, AnswerItemRequest> answerByOrder) {
		if (q.conditionQuestionOrder() == null || q.conditionOperator() == null || q.conditionValue() == null) {
			return true;
		}
		AnswerItemRequest parent = answerByOrder.get(q.conditionQuestionOrder());
		if (parent == null) {
			return false;
		}
		String expected = q.conditionValue().trim();
		return switch (q.conditionOperator()) {
			case SurveyBuilderDtos.OP_EQUALS -> {
				if (parent.scaleValue() != null) {
					yield Objects.equals(String.valueOf(parent.scaleValue()), expected);
				}
				if (parent.textValue() != null && !parent.textValue().isBlank()) {
					yield parent.textValue().trim().equalsIgnoreCase(expected);
				}
				if (parent.selectedOptions() != null) {
					yield parent.selectedOptions().stream().anyMatch(o -> o.trim().equalsIgnoreCase(expected));
				}
				yield false;
			}
			case SurveyBuilderDtos.OP_CONTAINS -> {
				if (parent.selectedOptions() != null) {
					yield parent.selectedOptions().stream()
							.anyMatch(o -> o.toLowerCase(Locale.ROOT).contains(expected.toLowerCase(Locale.ROOT)));
				}
				if (parent.textValue() != null) {
					yield parent.textValue().toLowerCase(Locale.ROOT).contains(expected.toLowerCase(Locale.ROOT));
				}
				yield false;
			}
			case SurveyBuilderDtos.OP_LTE -> {
				Integer val = parseNumericAnswer(parent);
				Integer target = tryParseInt(expected);
				yield val != null && target != null && val <= target;
			}
			case SurveyBuilderDtos.OP_GTE -> {
				Integer val = parseNumericAnswer(parent);
				Integer target = tryParseInt(expected);
				yield val != null && target != null && val >= target;
			}
			default -> true;
		};
	}

	private Object extractAnswerValue(QuestionRow q, AnswerItemRequest ans) {
		if (ans == null) {
			return null;
		}
		return switch (q.questionType()) {
			case SurveyBuilderDtos.TYPE_SINGLE_CHOICE -> {
				if (ans.selectedOptions() != null && !ans.selectedOptions().isEmpty()) {
					String choice = ans.selectedOptions().getFirst().trim();
					yield choice.isEmpty() ? null : choice;
				}
				yield trimToNull(ans.textValue());
			}
			case SurveyBuilderDtos.TYPE_MULTI_CHOICE -> {
				if (ans.selectedOptions() == null) {
					yield null;
				}
				List<String> cleaned = ans.selectedOptions().stream()
						.filter(Objects::nonNull)
						.map(String::trim)
						.filter(s -> !s.isEmpty())
						.toList();
				yield cleaned.isEmpty() ? null : cleaned;
			}
			case SurveyBuilderDtos.TYPE_RATING_SCALE -> {
				if (ans.scaleValue() == null) {
					yield null;
				}
				if (ans.scaleValue() < q.scaleMin() || ans.scaleValue() > q.scaleMax()) {
					throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, "INVALID_SCALE_VALUE",
							"Điểm đánh giá câu \"" + q.questionText() + "\" phải nằm trong khoảng "
									+ q.scaleMin() + "–" + q.scaleMax() + ".");
				}
				yield ans.scaleValue();
			}
			case SurveyBuilderDtos.TYPE_TEXT -> trimToNull(ans.textValue());
			default -> null;
		};
	}

	private ValidatedTemplate validateTemplate(UpsertSurveyTemplateRequest request) {
		if (request == null) {
			throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, "VALIDATION_ERROR",
					"Thiếu thông tin bảng khảo sát.");
		}
		String title = request.title() == null ? "" : request.title().trim();
		if (title.isEmpty() || title.length() > 160) {
			throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, "INVALID_TITLE",
					"Tiêu đề khảo sát bắt buộc nhập và tối đa 160 ký tự.");
		}
		String industry = request.industry() == null || request.industry().isBlank()
				? "CUSTOM"
				: request.industry().trim().toUpperCase(Locale.ROOT);
		if (!VALID_INDUSTRIES.contains(industry)) {
			throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, "INVALID_INDUSTRY",
					"Ngành khảo sát không hợp lệ.");
		}
		if (request.questions() == null || request.questions().isEmpty()) {
			throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, "QUESTIONS_REQUIRED",
					"Bảng khảo sát phải có ít nhất 1 câu hỏi.");
		}

		List<QuestionRow> validatedQuestions = new ArrayList<>();
		int index = 1;
		for (UpsertQuestionRequest q : request.questions()) {
			int order = index++;
			String qText = q.questionText() == null ? "" : q.questionText().trim();
			if (qText.isEmpty()) {
				throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, "INVALID_QUESTION_TEXT",
						"Nội dung câu hỏi số " + order + " không được để trống.");
			}
			String qType = q.questionType() == null ? "" : q.questionType().trim().toUpperCase(Locale.ROOT);
			if (!VALID_QUESTION_TYPES.contains(qType)) {
				throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, "INVALID_QUESTION_TYPE",
						"Loại câu hỏi không hợp lệ: " + qType);
			}

			List<String> options = q.options() == null ? List.of() : q.options().stream()
					.filter(Objects::nonNull)
					.map(String::trim)
					.filter(s -> !s.isEmpty())
					.toList();
			if ((SurveyBuilderDtos.TYPE_SINGLE_CHOICE.equals(qType)
					|| SurveyBuilderDtos.TYPE_MULTI_CHOICE.equals(qType)) && options.size() < 2) {
				throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, "OPTIONS_REQUIRED",
						"Câu hỏi trắc nghiệm số " + order + " phải có ít nhất 2 lựa chọn.");
			}

			int scaleMin = q.scaleMin() != null ? q.scaleMin() : 1;
			int scaleMax = q.scaleMax() != null ? q.scaleMax() : 5;
			if (SurveyBuilderDtos.TYPE_RATING_SCALE.equals(qType) && (scaleMin < 0 || scaleMax <= scaleMin || scaleMax > 10)) {
				throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, "INVALID_SCALE_RANGE",
						"Thang điểm câu số " + order + " không hợp lệ.");
			}

			Integer condOrder = q.conditionQuestionOrder();
			String condOp = trimToNull(q.conditionOperator());
			String condVal = trimToNull(q.conditionValue());
			if (condOrder != null) {
				if (condOrder < 1 || condOrder >= order) {
					throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, "INVALID_CONDITION_ORDER",
							"Điều kiện hiển thị của câu " + order + " chỉ được tham chiếu tới câu hỏi đứng trước.");
				}
				if (condOp == null || !VALID_OPERATORS.contains(condOp.toUpperCase(Locale.ROOT)) || condVal == null) {
					throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, "INVALID_CONDITION_RULE",
							"Điều kiện hiển thị của câu " + order + " thiếu toán tử hoặc giá trị so sánh.");
				}
				condOp = condOp.toUpperCase(Locale.ROOT);
			} else {
				condOp = null;
				condVal = null;
			}

			validatedQuestions.add(new QuestionRow(
					null,
					null,
					order,
					qText,
					qType,
					options,
					scaleMin,
					scaleMax,
					q.required() == null || q.required(),
					condOrder,
					condOp,
					condVal));
		}

		boolean npsEnabled = request.npsEnabled() == null || request.npsEnabled();
		String npsPrompt = trimToNull(request.npsPrompt());
		if (npsPrompt == null) {
			npsPrompt = DEFAULT_NPS_PROMPT;
		}
		boolean active = request.active() == null || request.active();
		return new ValidatedTemplate(
				request.branchId(),
				title,
				trimToNull(request.description()),
				industry,
				npsEnabled,
				npsPrompt,
				active,
				validatedQuestions);
	}

	private static List<IndustryPresetDto> buildIndustryPresets() {
		return List.of(
				new IndustryPresetDto(
						"DENTAL",
						"Nha khoa",
						"Khảo sát Trải nghiệm Phòng khám Nha khoa",
						"Đo lường sự êm ái khi điều trị, tư vấn phác đồ bác sĩ và vệ sinh vô trùng.",
						List.of(
								new SurveyQuestionDto(null, 1, "Bạn vừa thực hiện dịch vụ nào tại nha khoa?",
										SurveyBuilderDtos.TYPE_SINGLE_CHOICE,
										List.of("Khám & Lấy cao răng", "Trám / Nhổ răng", "Niềng răng / Chỉnh nha", "Bọc răng sứ / Implant"),
										1, 5, true, null, null, null),
								new SurveyQuestionDto(null, 2, "Mức độ êm ái và nhẹ nhàng của bác sĩ trong quá trình điều trị?",
										SurveyBuilderDtos.TYPE_RATING_SCALE, List.of(), 1, 5, true, null, null, null),
								new SurveyQuestionDto(null, 3, "Bác sĩ và phụ tá có điểm nào khiến bạn chưa thoải mái?",
										SurveyBuilderDtos.TYPE_TEXT, List.of(), 1, 5, true, 2, SurveyBuilderDtos.OP_LTE, "3"),
								new SurveyQuestionDto(null, 4, "Yếu tố nào bạn hài lòng nhất hôm nay?",
										SurveyBuilderDtos.TYPE_MULTI_CHOICE,
										List.of("Bác sĩ tư vấn rõ ràng", "Phòng khám sạch sẽ", "Không phải chờ lâu", "Chi phí minh bạch"),
										1, 5, false, null, null, null))),
				new IndustryPresetDto(
						"SPA",
						"Spa & Làm đẹp",
						"Khảo sát Trải nghiệm Liệu trình Spa",
						"Đánh giá tay nghề kỹ thuật viên, không gian thư giãn và hiệu quả chăm sóc.",
						List.of(
								new SurveyQuestionDto(null, 1, "Bạn đánh giá tay nghề kỹ thuật viên hôm nay thế nào?",
										SurveyBuilderDtos.TYPE_RATING_SCALE, List.of(), 1, 5, true, null, null, null),
								new SurveyQuestionDto(null, 2, "Không gian, mùi hương và âm nhạc tại phòng trị liệu?",
										SurveyBuilderDtos.TYPE_SINGLE_CHOICE,
										List.of("Rất thư giãn", "Ổn", "Hơi ồn / cần cải thiện"),
										1, 5, true, null, null, null),
								new SurveyQuestionDto(null, 3, " Vui lòng chia sẻ điều khiến không gian chưa trọn vẹn:",
										SurveyBuilderDtos.TYPE_TEXT, List.of(), 1, 5, true, 2, SurveyBuilderDtos.OP_EQUALS, "Hơi ồn / cần cải thiện"),
								new SurveyQuestionDto(null, 4, "Dịch vụ bạn quan tâm cho lần ghé tới?",
										SurveyBuilderDtos.TYPE_MULTI_CHOICE,
										List.of("Chăm sóc da chuyên sâu", "Massage cổ vai gáy", "Gội đầu dưỡng sinh", "Triệt lông / Công nghệ cao"),
										1, 5, false, null, null, null))),
				new IndustryPresetDto(
						"FNB",
						"Nhà hàng & Cà phê (F&B)",
						"Khảo sát Chất lượng Món & Phục vụ F&B",
						"Thu thập phản hồi nhanh về hương vị món ăn, đồ uống và tốc độ lên món.",
						List.of(
								new SurveyQuestionDto(null, 1, "Bạn dùng bữa theo hình thức nào?",
										SurveyBuilderDtos.TYPE_SINGLE_CHOICE,
										List.of("Dùng tại quán", "Mua mang đi", "Đặt giao hàng"),
										1, 5, true, null, null, null),
								new SurveyQuestionDto(null, 2, "Chất lượng món ăn / đồ uống hôm nay đạt mấy điểm?",
										SurveyBuilderDtos.TYPE_RATING_SCALE, List.of(), 1, 5, true, null, null, null),
								new SurveyQuestionDto(null, 3, "Món nào chưa hợp khẩu vị để bếp điều chỉnh ngay?",
										SurveyBuilderDtos.TYPE_TEXT, List.of(), 1, 5, true, 2, SurveyBuilderDtos.OP_LTE, "3"),
								new SurveyQuestionDto(null, 4, "Điểm cộng bạn ấn tượng tại quán?",
										SurveyBuilderDtos.TYPE_MULTI_CHOICE,
										List.of("Đồ ăn/uống ngon", "Nhân viên thân thiện", "Lên món nhanh", "Không gian đẹp"),
										1, 5, false, null, null, null))),
				new IndustryPresetDto(
						"HOTEL",
						"Khách sạn & Lưu trú",
						"Khảo sát Trải nghiệm Lưu trú Khách sạn",
						"Đánh giá thủ tục nhận phòng, độ sạch sẽ buồng phòng và tiện ích nghỉ dưỡng.",
						List.of(
								new SurveyQuestionDto(null, 1, "Độ sạch sẽ và tiện nghi của phòng nghỉ?",
										SurveyBuilderDtos.TYPE_RATING_SCALE, List.of(), 1, 5, true, null, null, null),
								new SurveyQuestionDto(null, 2, "Hạng mục nào trong phòng cần bộ phận buồng phòng khắc phục?",
										SurveyBuilderDtos.TYPE_TEXT, List.of(), 1, 5, true, 1, SurveyBuilderDtos.OP_LTE, "3"),
								new SurveyQuestionDto(null, 3, "Bạn đã sử dụng những tiện ích nào trong kỳ nghỉ?",
										SurveyBuilderDtos.TYPE_MULTI_CHOICE,
										List.of("Buffet sáng", "Hồ bơi / Gym", "Đưa đón sân bay", "Quầy Bar / Nhà hàng"),
										1, 5, false, null, null, null),
								new SurveyQuestionDto(null, 4, "Tốc độ làm thủ tục Check-in / Check-out của lễ tân?",
										SurveyBuilderDtos.TYPE_SINGLE_CHOICE,
										List.of("Nhanh chóng (< 5 phút)", "Bình thường", "Chờ lâu"),
										1, 5, true, null, null, null))));
	}

	private MembershipRow requireMembership(String token, UUID userId, UUID businessId) {
		if (businessId == null) {
			throw new ApiException(HttpStatus.BAD_REQUEST, "BUSINESS_ID_REQUIRED", "Thiếu mã doanh nghiệp.");
		}
		return accountRepository.findActiveMemberships(token, userId).stream()
				.filter(m -> businessId.equals(m.businessId()))
				.findFirst()
				.orElseThrow(() -> new ApiException(HttpStatus.FORBIDDEN, "FORBIDDEN",
						"Bạn không có quyền truy cập doanh nghiệp này."));
	}

	private MembershipRow requireManager(String token, UUID userId, UUID businessId) {
		MembershipRow m = requireMembership(token, userId, businessId);
		if (!canManage(m)) {
			throw new ApiException(HttpStatus.FORBIDDEN, "FORBIDDEN",
					"Chỉ Chủ cơ sở hoặc Quản lý chi nhánh mới được tạo hoặc chỉnh sửa bảng khảo sát.");
		}
		return m;
	}

	private static boolean canManage(MembershipRow membership) {
		String role = membership.roleName();
		return role != null && MANAGER_ROLES.contains(role.toUpperCase(Locale.ROOT));
	}

	private static String classifyNps(Integer score) {
		if (score == null) {
			return null;
		}
		if (score >= 9) {
			return "PROMOTER";
		}
		if (score >= 7) {
			return "PASSIVE";
		}
		return "DETRACTOR";
	}

	private static Integer parseNumericAnswer(AnswerItemRequest ans) {
		if (ans.scaleValue() != null) {
			return ans.scaleValue();
		}
		return tryParseInt(ans.textValue());
	}

	private static Integer tryParseInt(String s) {
		if (s == null || s.isBlank()) {
			return null;
		}
		try {
			return Integer.parseInt(s.trim());
		} catch (NumberFormatException ex) {
			return null;
		}
	}

	private static String trimToNull(String s) {
		if (s == null) {
			return null;
		}
		String t = s.trim();
		return t.isEmpty() ? null : t;
	}

	private SurveyTemplateDto toDto(TemplateRow t, List<QuestionRow> questions) {
		List<SurveyQuestionDto> qDtos = questions.stream()
				.map(q -> new SurveyQuestionDto(
						q.id(),
						q.sortOrder(),
						q.questionText(),
						q.questionType(),
						q.optionsJson() != null ? q.optionsJson() : List.of(),
						q.scaleMin(),
						q.scaleMax(),
						q.isRequired(),
						q.conditionQuestionOrder(),
						q.conditionOperator(),
						q.conditionValue()))
				.toList();
		return new SurveyTemplateDto(
				t.id(),
				t.businessId(),
				t.branchId(),
				t.title(),
				t.description(),
				t.industry(),
				t.npsEnabled(),
				t.npsPrompt(),
				t.isActive(),
				t.responseCount(),
				qDtos,
				t.createdAt(),
				t.updatedAt());
	}

	private record ValidatedTemplate(
			UUID branchId,
			String title,
			String description,
			String industry,
			boolean npsEnabled,
			String npsPrompt,
			boolean active,
			List<QuestionRow> questions) {
	}
}
