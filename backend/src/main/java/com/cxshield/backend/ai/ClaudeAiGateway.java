package com.cxshield.backend.ai;

import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import com.anthropic.client.AnthropicClient;
import com.anthropic.client.okhttp.AnthropicOkHttpClient;
import com.anthropic.core.JsonSchemaLocalValidation;
import com.anthropic.errors.AnthropicServiceException;
import com.anthropic.errors.RateLimitException;
import com.anthropic.models.beta.AnthropicBeta;
import com.anthropic.models.beta.messages.BetaOutputConfig;
import com.anthropic.models.beta.messages.MessageCreateParams;
import com.anthropic.models.beta.messages.StructuredMessage;
import com.anthropic.models.beta.messages.StructuredMessageCreateParams;

/**
 * Gọi Claude qua SDK chính thức {@code anthropic-java}. Khoá lấy từ {@code ANTHROPIC_API_KEY}; chưa có khoá thì mọi
 * lời gọi báo {@code AI_NOT_CONFIGURED} (không giả lập kết quả).
 * <p>
 * Kết quả dùng structured outputs (schema sinh từ record Java). Bật fallback phía server
 * ({@code fallbacks: "default"}) để yêu cầu bị bộ lọc an toàn từ chối được chạy lại trên model dự phòng.
 */
@Component
public class ClaudeAiGateway implements AiGateway {

	private static final Logger log = LoggerFactory.getLogger(ClaudeAiGateway.class);

	private final String model;
	private final AnthropicClient client;

	public ClaudeAiGateway(@Value("${cxshield.ai.api-key:}") String apiKey,
			@Value("${cxshield.ai.model:claude-opus-5-5}") String model) {
		this.model = model == null || model.isBlank() ? "claude-opus-5-5" : model.trim();
		this.client = apiKey == null || apiKey.isBlank() ? null
				: AnthropicOkHttpClient.builder().apiKey(apiKey.trim()).build();
	}

	@Override
	public boolean configured() {
		return client != null;
	}

	@Override
	public String model() {
		return model;
	}

	/** Dựng yêu cầu (tách riêng để test schema mà không gọi mạng). */
	<T> StructuredMessageCreateParams<T> buildParams(String system, String prompt, Class<T> type, long maxTokens) {
		return MessageCreateParams.builder()
			.model(model)
			.maxTokens(maxTokens)
			.system(system)
			.addBeta(AnthropicBeta.SERVER_SIDE_FALLBACK_2026_07_01)
			.fallbacksDefault()
			.outputConfig(type, BetaOutputConfig.Effort.MEDIUM, JsonSchemaLocalValidation.YES)
			.addUserMessage(prompt)
			.build();
	}

	@Override
	public <T> T structured(String system, String prompt, Class<T> type, long maxTokens) {
		if (client == null) {
			throw new AiException("AI_NOT_CONFIGURED",
					"Chưa cấu hình khoá AI (ANTHROPIC_API_KEY trong backend/.env). Thêm khoá rồi khởi động lại backend.");
		}
		StructuredMessageCreateParams<T> params = buildParams(system, prompt, type, maxTokens);
		StructuredMessage<T> response;
		try {
			response = client.beta().messages().create(params);
		}
		catch (RateLimitException ex) {
			throw new AiException("AI_RATE_LIMITED", "Dịch vụ AI đang quá tải, vui lòng thử lại sau ít phút.", ex);
		}
		catch (AnthropicServiceException ex) {
			log.warn("Claude API lỗi {}: {}", ex.statusCode(), ex.getMessage());
			throw new AiException("AI_ERROR", "Dịch vụ AI trả lỗi " + ex.statusCode() + ".", ex);
		}
		catch (RuntimeException ex) {
			log.warn("Không gọi được Claude API: {}", ex.getClass().getSimpleName());
			throw new AiException("AI_UNAVAILABLE", "Không kết nối được dịch vụ AI.", ex);
		}
		String stop = response.stopReason().map(Object::toString).orElse("");
		if ("refusal".equals(stop)) {
			throw new AiException("AI_REFUSED", "AI từ chối xử lý nội dung này.");
		}
		if ("max_tokens".equals(stop)) {
			throw new AiException("AI_TRUNCATED", "Kết quả AI quá dài, hãy thu hẹp khoảng thời gian rồi thử lại.");
		}
		Optional<T> result = response.content().stream().flatMap(block -> block.text().stream()).map(t -> t.text())
			.findFirst();
		return result.orElseThrow(() -> new AiException("AI_EMPTY", "AI không trả về kết quả."));
	}

}
