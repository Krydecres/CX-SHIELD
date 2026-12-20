package com.cxshield.backend.ai;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import com.cxshield.backend.ai.AiGateway.AiException;
import com.cxshield.backend.ai.DigestService.DigestAnalysis;
import com.cxshield.backend.ai.FeedbackTopicAiService.RootCauseAnalysis;
import com.cxshield.backend.ai.FeedbackTopicAiService.TopicClassification;

class GeminiAiGatewayTest {

	private static final String URL = "https://generativelanguage.googleapis.com/v1beta/models/gemini-3.8-flash:generateContent";

	private MockRestServiceServer server;
	private GeminiAiGateway gateway;

	@BeforeEach
	void setUp() {
		RestClient.Builder builder = RestClient.builder();
		server = MockRestServiceServer.bindTo(builder).build();
		gateway = new GeminiAiGateway(" test-key ", "", builder);
	}

	@Test
	void withoutKeyReportsNotConfiguredInsteadOfFaking() {
		GeminiAiGateway empty = new GeminiAiGateway("", "");

		assertThat(empty.configured()).isFalse();
		assertThat(empty.model()).isEqualTo("gemini-3.8-flash");
		assertThatThrownBy(() -> empty.structured("s", "p", TopicClassification.class, 100))
			.isInstanceOf(AiException.class)
			.hasMessageContaining("GEMINI_API_KEY")
			.extracting(ex -> ((AiException) ex).code())
			.isEqualTo("AI_NOT_CONFIGURED");
	}

	@Test
	void sendsSchemaWithKeyInHeaderAndParsesResult() {
		String schema = "$.generationConfig.responseFormat.text.schema";
		server.expect(requestTo(URL))
			.andExpect(header("x-goog-api-key", "test-key"))
			.andExpect(jsonPath("$.systemInstruction.parts[0].text").value("hệ thống"))
			.andExpect(jsonPath("$.contents[0].parts[0].text").value("góp ý"))
			.andExpect(jsonPath("$.generationConfig.responseFormat.text.mimeType").value("APPLICATION_JSON"))
			.andExpect(jsonPath(schema + ".properties.assignments.type").value("array"))
			.andExpect(jsonPath(schema + ".properties.assignments.items.properties.index.type").value("integer"))
			.andExpect(jsonPath(schema + ".properties.assignments.items.properties.confidence.description").exists())
			.andRespond(withSuccess("""
					{"candidates":[{"finishReason":"STOP","content":{"parts":[
					 {"thought":true,"text":"suy luận"},
					 {"text":"{\\"assignments\\":[{\\"index\\":1,\\"topics\\":[\\"Vệ sinh\\"],"},
					 {"text":"\\"confidence\\":0.9}]}"}]}}]}""", MediaType.APPLICATION_JSON));

		TopicClassification result = gateway.structured("hệ thống", "góp ý", TopicClassification.class, 8000);

		server.verify();
		assertThat(result.assignments()).hasSize(1);
		assertThat(result.assignments().getFirst().topics()).containsExactly("Vệ sinh");
		assertThat(result.assignments().getFirst().confidence()).isEqualTo(0.9);
	}

	@Test
	void buildsSchemaForEveryAiResult() {
		assertThat(GeminiAiGateway.schema(RootCauseAnalysis.class).toString()).contains("rootCauses", "evidenceCount");
		assertThat(GeminiAiGateway.schema(DigestAnalysis.class).toString()).contains("headline", "actions");
	}

	@ParameterizedTest
	@CsvSource(delimiter = '|', textBlock = """
			{"promptFeedback":{"blockReason":"SAFETY"}} | AI_REFUSED
			{"candidates":[{"finishReason":"SAFETY"}]} | AI_REFUSED
			{"candidates":[{"finishReason":"MAX_TOKENS","content":{"parts":[{"text":"{"}]}}]} | AI_TRUNCATED
			{"candidates":[{"finishReason":"STOP"}]} | AI_EMPTY
			{"candidates":[{"finishReason":"STOP","content":{"parts":[{"text":"không phải JSON"}]}}]} | AI_BAD_RESPONSE
			""")
	void unusableAnswersBecomeClearErrors(String body, String code) {
		server.expect(requestTo(URL)).andRespond(withSuccess(body, MediaType.APPLICATION_JSON));

		assertCode(code);
	}

	@ParameterizedTest
	@CsvSource({ "429,RESOURCE_EXHAUSTED,AI_RATE_LIMITED", "400,API_KEY_INVALID,AI_KEY_INVALID",
			"403,PERMISSION_DENIED,AI_KEY_INVALID", "404,NOT_FOUND,AI_MODEL_NOT_FOUND",
			"400,INVALID_ARGUMENT,AI_ERROR", "503,UNAVAILABLE,AI_ERROR" })
	void httpErrorsBecomeClearErrors(int status, String reason, String code) {
		server.expect(requestTo(URL))
			.andRespond(withStatus(HttpStatus.valueOf(status)).contentType(MediaType.APPLICATION_JSON)
				.body("{\"error\":{\"status\":\"" + reason + "\"}}"));

		assertCode(code);
	}

	private void assertCode(String code) {
		assertThatThrownBy(() -> gateway.structured("s", "p", TopicClassification.class, 100))
			.isInstanceOf(AiException.class)
			.extracting(ex -> ((AiException) ex).code())
			.isEqualTo(code);
	}

}
