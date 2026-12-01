package com.cxshield.backend.service;

import com.cxshield.backend.config.CxShieldProperties;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class RecaptchaServiceTest {

    private static final String SITEVERIFY_URL = "https://www.google.com/recaptcha/api/siteverify";

    private CxShieldProperties properties(boolean enabled, String secret, double minScore, List<String> hostnames) {
        return new CxShieldProperties(
                null,
                null,
                null,
                null,
                null,
                null,
                new CxShieldProperties.Recaptcha(enabled, secret, minScore, hostnames)
        );
    }

    @Test
    @DisplayName("E19.3: Token hợp lệ, score đủ, đúng action và hostname -> trả về score")
    void verify_validToken_returnsScore() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo(SITEVERIFY_URL))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess(
                        "{\"success\":true,\"score\":0.85,\"action\":\"submit_feedback\",\"hostname\":\"app.cxshield.vn\"}",
                        MediaType.APPLICATION_JSON
                ));

        RecaptchaService service = new RecaptchaService(
                properties(true, "test-secret", 0.5, List.of("app.cxshield.vn")),
                builder
        );

        Optional<BigDecimal> result = service.verify("valid-token", RecaptchaService.ACTION_SUBMIT_FEEDBACK);

        assertTrue(result.isPresent());
        assertEquals(new BigDecimal("0.85"), result.get());
        server.verify();
    }

    @Test
    @DisplayName("E19.3: Google trả về success=false -> từ chối")
    void verify_successFalse_throws() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo(SITEVERIFY_URL))
                .andRespond(withSuccess("{\"success\":false,\"error-codes\":[\"invalid-input-response\"]}", MediaType.APPLICATION_JSON));

        RecaptchaService service = new RecaptchaService(
                properties(true, "test-secret", 0.5, List.of("localhost")),
                builder
        );

        assertThrows(IllegalArgumentException.class,
                () -> service.verify("bad-token", RecaptchaService.ACTION_SUBMIT_FEEDBACK));
        server.verify();
    }

    @Test
    @DisplayName("E19.3: Score dưới ngưỡng -> từ chối")
    void verify_lowScore_throws() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo(SITEVERIFY_URL))
                .andRespond(withSuccess(
                        "{\"success\":true,\"score\":0.2,\"action\":\"submit_feedback\",\"hostname\":\"localhost\"}",
                        MediaType.APPLICATION_JSON
                ));

        RecaptchaService service = new RecaptchaService(
                properties(true, "test-secret", 0.5, List.of("localhost")),
                builder
        );

        assertThrows(IllegalArgumentException.class,
                () -> service.verify("low-score-token", RecaptchaService.ACTION_SUBMIT_FEEDBACK));
        server.verify();
    }

    @Test
    @DisplayName("E19.3: Sai action -> từ chối")
    void verify_wrongAction_throws() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo(SITEVERIFY_URL))
                .andRespond(withSuccess(
                        "{\"success\":true,\"score\":0.9,\"action\":\"login\",\"hostname\":\"localhost\"}",
                        MediaType.APPLICATION_JSON
                ));

        RecaptchaService service = new RecaptchaService(
                properties(true, "test-secret", 0.5, List.of("localhost")),
                builder
        );

        assertThrows(IllegalArgumentException.class,
                () -> service.verify("wrong-action-token", RecaptchaService.ACTION_SUBMIT_FEEDBACK));
        server.verify();
    }

    @Test
    @DisplayName("E19.3: Sai hostname -> từ chối")
    void verify_wrongHostname_throws() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo(SITEVERIFY_URL))
                .andRespond(withSuccess(
                        "{\"success\":true,\"score\":0.9,\"action\":\"submit_feedback\",\"hostname\":\"evil.com\"}",
                        MediaType.APPLICATION_JSON
                ));

        RecaptchaService service = new RecaptchaService(
                properties(true, "test-secret", 0.5, List.of("app.cxshield.vn")),
                builder
        );

        assertThrows(IllegalArgumentException.class,
                () -> service.verify("wrong-host-token", RecaptchaService.ACTION_SUBMIT_FEEDBACK));
        server.verify();
    }

    @Test
    @DisplayName("E19.3: Google API trả lỗi 500 -> xử lý an toàn và từ chối")
    void verify_googleServerError_throws() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo(SITEVERIFY_URL))
                .andRespond(withServerError());

        RecaptchaService service = new RecaptchaService(
                properties(true, "test-secret", 0.5, List.of("localhost")),
                builder
        );

        assertThrows(IllegalArgumentException.class,
                () -> service.verify("any-token", RecaptchaService.ACTION_SUBMIT_FEEDBACK));
        server.verify();
    }

    @Test
    @DisplayName("E19.3: Google API timeout -> xử lý an toàn và từ chối")
    void verify_googleTimeout_throws() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo(SITEVERIFY_URL))
                .andRespond(request -> {
                    throw new ResourceAccessException("Read timed out");
                });

        RecaptchaService service = new RecaptchaService(
                properties(true, "test-secret", 0.5, List.of("localhost")),
                builder
        );

        assertThrows(IllegalArgumentException.class,
                () -> service.verify("any-token", RecaptchaService.ACTION_SUBMIT_FEEDBACK));
        server.verify();
    }

    @Test
    @DisplayName("E19.3: Token thiếu hoặc rỗng -> từ chối ngay không gọi Google")
    void verify_missingToken_throws() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();

        RecaptchaService service = new RecaptchaService(
                properties(true, "test-secret", 0.5, List.of("localhost")),
                builder
        );

        assertThrows(IllegalArgumentException.class,
                () -> service.verify("   ", RecaptchaService.ACTION_SUBMIT_FEEDBACK));
        assertThrows(IllegalArgumentException.class,
                () -> service.verify(null, RecaptchaService.ACTION_SUBMIT_FEEDBACK));
        server.verify();
    }

    @Test
    @DisplayName("E19.3: Bật reCAPTCHA nhưng thiếu secret key -> không bypass")
    void verify_enabledWithoutSecret_throws() {
        RestClient.Builder builder = RestClient.builder();
        RecaptchaService service = new RecaptchaService(
                properties(true, "", 0.5, List.of()),
                builder
        );

        assertThrows(IllegalStateException.class,
                () -> service.verify("any-token", RecaptchaService.ACTION_SUBMIT_FEEDBACK));
    }

    @Test
    @DisplayName("E19.3: Bật reCAPTCHA nhưng thiếu allowedHostnames (null/rỗng/whitespace) -> fail closed")
    void verify_enabledWithoutAllowedHostnames_throws() {
        RestClient.Builder builder = RestClient.builder();

        RecaptchaService nullHosts = new RecaptchaService(
                properties(true, "test-secret", 0.5, null),
                builder
        );
        RecaptchaService emptyHosts = new RecaptchaService(
                properties(true, "test-secret", 0.5, List.of()),
                builder
        );
        RecaptchaService blankHosts = new RecaptchaService(
                properties(true, "test-secret", 0.5, List.of("   ", "\t")),
                builder
        );

        assertThrows(IllegalStateException.class,
                () -> nullHosts.verify("any-token", RecaptchaService.ACTION_SUBMIT_FEEDBACK));
        assertThrows(IllegalStateException.class,
                () -> emptyHosts.verify("any-token", RecaptchaService.ACTION_SUBMIT_FEEDBACK));
        assertThrows(IllegalStateException.class,
                () -> blankHosts.verify("any-token", RecaptchaService.ACTION_SUBMIT_FEEDBACK));
    }
}
