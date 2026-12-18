package com.cxshield.backend.ai;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

import com.anthropic.models.beta.messages.StructuredMessageCreateParams;
import com.cxshield.backend.ai.AiGateway.AiException;
import com.cxshield.backend.ai.FeedbackTopicAiService.RootCauseAnalysis;
import com.cxshield.backend.ai.FeedbackTopicAiService.TopicClassification;

class ClaudeAiGatewayTest {

	@Test
	void withoutKeyReportsNotConfiguredInsteadOfFaking() {
		ClaudeAiGateway gateway = new ClaudeAiGateway("", "");

		assertThat(gateway.configured()).isFalse();
		assertThat(gateway.model()).isEqualTo("claude-opus-5-5");
		assertThatThrownBy(() -> gateway.structured("s", "p", TopicClassification.class, 100))
			.isInstanceOf(AiException.class)
			.hasMessageContaining("ANTHROPIC_API_KEY")
			.extracting(ex -> ((AiException) ex).code())
			.isEqualTo("AI_NOT_CONFIGURED");
	}

	@Test
	void buildsStructuredRequestWithSchemaAndFallback() {
		ClaudeAiGateway gateway = new ClaudeAiGateway("sk-test", "claude-opus-5-5");

		StructuredMessageCreateParams<TopicClassification> params = gateway.buildParams("hệ thống", "góp ý",
				TopicClassification.class, 8000);
		String body = params.rawParams()._body().toString();

		assertThat(gateway.configured()).isTrue();
		assertThat(body).contains("claude-opus-5-5").contains("assignments").contains("confidence");
		assertThat(params.rawParams().betas().map(Object::toString).orElseThrow())
			.contains("server-side-fallback-2026-07-01");
		// Schema cho báo cáo nguyên nhân gốc rễ cũng phải sinh được.
		assertThat(gateway.buildParams("s", "p", RootCauseAnalysis.class, 8000).rawParams()._body().toString())
			.contains("rootCauses");
	}

}
