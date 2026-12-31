package com.cxshield.backend.ai;

import java.lang.reflect.ParameterizedType;
import java.lang.reflect.RecordComponent;
import java.lang.reflect.Type;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import com.fasterxml.jackson.annotation.JsonPropertyDescription;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * Gọi Google Gemini qua REST API {@code generateContent}. Khoá lấy từ {@code GEMINI_API_KEY}; chưa có khoá thì mọi
 * lời gọi báo {@code AI_NOT_CONFIGURED} (không giả lập kết quả).
 * <p>
 * Kết quả buộc theo JSON schema sinh từ record Java. Khoá gửi bằng header, không đặt trong URL để không lọt vào log.
 */
@Component
public class GeminiAiGateway implements AiGateway {

	static final String DEFAULT_MODEL = "gemini-3.8-flash";
	private static final String URL = "https://generativelanguage.googleapis.com/v1beta/models/{model}:generateContent";
	/** Token suy luận của Gemini tính chung vào maxOutputTokens nên cộng thêm để câu trả lời không bị cắt. */
	private static final long THINKING_ALLOWANCE = 8000;
	private static final ObjectMapper JSON = new ObjectMapper()
		.configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);
	private static final Logger log = LoggerFactory.getLogger(GeminiAiGateway.class);

	private final String apiKey;
	private final String model;
	private final RestClient client;

	@Autowired
	public GeminiAiGateway(@Value("${cxshield.ai.api-key:}") String apiKey,
			@Value("${cxshield.ai.model:" + DEFAULT_MODEL + "}") String model) {
		this(apiKey, model, RestClient.builder().requestFactory(timeouts()));
	}

	GeminiAiGateway(String apiKey, String model, RestClient.Builder builder) {
		this.apiKey = apiKey == null ? "" : apiKey.trim();
		this.model = model == null || model.isBlank() ? DEFAULT_MODEL : model.trim();
		this.client = builder.build();
	}

	private static SimpleClientHttpRequestFactory timeouts() {
		SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
		factory.setConnectTimeout(Duration.ofSeconds(10));
		factory.setReadTimeout(Duration.ofSeconds(120));
		return factory;
	}

	@Override
	public boolean configured() {
		return !apiKey.isEmpty();
	}

	@Override
	public String model() {
		return model;
	}

	@Override
	public <T> T structured(String system, String prompt, Class<T> type, long maxTokens) {
		if (!configured()) {
			throw new AiException("AI_NOT_CONFIGURED",
					"Chưa cấu hình khoá AI (GEMINI_API_KEY trong backend/.env). Thêm khoá rồi khởi động lại backend.");
		}
		String body;
		try {
			body = client.post()
				.uri(URL, model)
				.header("x-goog-api-key", apiKey)
				.contentType(MediaType.APPLICATION_JSON)
				.body(request(system, prompt, type, maxTokens))
				.retrieve()
				.body(String.class);
		}
		catch (RestClientResponseException ex) {
			throw httpError(ex);
		}
		catch (RestClientException ex) {
			log.warn("Không gọi được Gemini API: {}", ex.getClass().getSimpleName());
			throw new AiException("AI_UNAVAILABLE", "Không kết nối được dịch vụ AI.", ex);
		}
		return parse(body, type);
	}

	private Map<String, Object> request(String system, String prompt, Class<?> type, long maxTokens) {
		Map<String, Object> config = new LinkedHashMap<>();
		config.put("maxOutputTokens", maxTokens + THINKING_ALLOWANCE);
		config.put("responseFormat", Map.of("text", Map.of("mimeType", "APPLICATION_JSON", "schema", schema(type))));
		Map<String, Object> body = new LinkedHashMap<>();
		body.put("systemInstruction", Map.of("parts", List.of(Map.of("text", system))));
		body.put("contents", List.of(Map.of("role", "user", "parts", List.of(Map.of("text", prompt)))));
		body.put("generationConfig", config);
		return body;
	}

	private AiException httpError(RestClientResponseException ex) {
		int status = ex.getStatusCode().value();
		log.warn("Gemini API trả lỗi {}", status);
		if (status == 429) {
			return new AiException("AI_RATE_LIMITED",
					"Dịch vụ AI đã hết lượt gọi cho phép hoặc đang quá tải, vui lòng thử lại sau.", ex);
		}
		if (status == 401 || status == 403 || ex.getResponseBodyAsString().contains("API_KEY_INVALID")) {
			return new AiException("AI_KEY_INVALID",
					"Khoá AI không hợp lệ hoặc không có quyền. Kiểm tra GEMINI_API_KEY trong backend/.env.", ex);
		}
		if (status == 404) {
			return new AiException("AI_MODEL_NOT_FOUND",
					"Không tìm thấy model AI \"" + model + "\". Kiểm tra AI_MODEL trong backend/.env.", ex);
		}
		return new AiException("AI_ERROR", "Dịch vụ AI trả lỗi " + status + ".", ex);
	}

	private static <T> T parse(String body, Class<T> type) {
		try {
			JsonNode root = JSON.readTree(body == null ? "" : body);
			JsonNode candidate = root.path("candidates").path(0);
			String finish = candidate.path("finishReason").asText("");
			if (root.path("promptFeedback").hasNonNull("blockReason")
					|| List.of("SAFETY", "BLOCKLIST", "PROHIBITED_CONTENT", "SPII", "RECITATION").contains(finish)) {
				throw new AiException("AI_REFUSED", "AI từ chối xử lý nội dung này.");
			}
			if ("MAX_TOKENS".equals(finish)) {
				throw new AiException("AI_TRUNCATED",
						"Kết quả AI quá dài, hãy thu hẹp khoảng thời gian rồi thử lại.");
			}
			StringBuilder text = new StringBuilder();
			for (JsonNode part : candidate.path("content").path("parts")) {
				if (!part.path("thought").asBoolean(false)) {
					text.append(part.path("text").asText(""));
				}
			}
			if (text.toString().isBlank()) {
				throw new AiException("AI_EMPTY", "AI không trả về kết quả.");
			}
			T result = JSON.readValue(text.toString(), type);
			if (result == null) {
				throw new AiException("AI_EMPTY", "AI không trả về kết quả.");
			}
			return result;
		}
		catch (JsonProcessingException ex) {
			throw new AiException("AI_BAD_RESPONSE", "Kết quả AI sai định dạng, vui lòng thử lại.", ex);
		}
	}

	/** JSON schema từ kiểu Java: record, List, String, số và boolean. */
	static Map<String, Object> schema(Type type) {
		Map<String, Object> schema = new LinkedHashMap<>();
		if (type instanceof ParameterizedType list && list.getRawType() == List.class) {
			schema.put("type", "array");
			schema.put("items", schema(list.getActualTypeArguments()[0]));
		}
		else if (type == String.class) {
			schema.put("type", "string");
		}
		else if (type == int.class || type == long.class) {
			schema.put("type", "integer");
		}
		else if (type == double.class) {
			schema.put("type", "number");
		}
		else if (type == boolean.class) {
			schema.put("type", "boolean");
		}
		else if (type instanceof Class<?> record && record.isRecord()) {
			Map<String, Object> properties = new LinkedHashMap<>();
			List<String> required = new ArrayList<>();
			for (RecordComponent component : record.getRecordComponents()) {
				Map<String, Object> property = schema(component.getGenericType());
				JsonPropertyDescription description = component.getAccessor()
					.getAnnotation(JsonPropertyDescription.class);
				if (description != null) {
					property.put("description", description.value());
				}
				properties.put(component.getName(), property);
				required.add(component.getName());
			}
			schema.put("type", "object");
			schema.put("properties", properties);
			schema.put("required", required);
		}
		else {
			throw new IllegalArgumentException("Kiểu chưa hỗ trợ trong schema AI: " + type);
		}
		return schema;
	}

}
