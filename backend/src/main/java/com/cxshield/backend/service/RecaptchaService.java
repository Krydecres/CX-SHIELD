package com.cxshield.backend.service;

import com.cxshield.backend.config.CxShieldProperties;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.util.List;
import java.util.Optional;

@Service
public class RecaptchaService {

    private static final Logger log = LoggerFactory.getLogger(RecaptchaService.class);
    private static final String SITEVERIFY_URL = "https://www.google.com/recaptcha/api/siteverify";
    public static final String ACTION_SUBMIT_FEEDBACK = "submit_feedback";

    private final CxShieldProperties properties;
    private final RestClient restClient;

    @Autowired
    public RecaptchaService(CxShieldProperties properties) {
        this(properties, defaultBuilder());
    }

    RecaptchaService(CxShieldProperties properties, RestClient.Builder builder) {
        this.properties = properties;
        this.restClient = builder.build();
    }

    private static RestClient.Builder defaultBuilder() {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(3));
        factory.setReadTimeout(Duration.ofSeconds(5));
        return RestClient.builder().requestFactory(factory);
    }

    /**
     * Xác minh reCAPTCHA v3 token với Google Siteverify.
     * Trả về Optional.empty() nếu reCAPTCHA đang tắt (RECAPTCHA_ENABLED=false).
     * Trả về Optional.of(score) nếu xác minh thành công.
     */
    public Optional<BigDecimal> verify(String token, String expectedAction) {
        CxShieldProperties.Recaptcha config = properties.recaptcha();
        if (config == null || !config.enabled()) {
            return Optional.empty();
        }

        if (config.secretKey() == null || config.secretKey().isBlank()) {
            log.error("reCAPTCHA đang bật nhưng thiếu RECAPTCHA_SECRET_KEY");
            throw new IllegalStateException("Hệ thống xác minh reCAPTCHA chưa được cấu hình đúng");
        }

        List<String> nonBlankHosts = config.allowedHostnames() == null
                ? List.of()
                : config.allowedHostnames().stream()
                        .filter(h -> h != null && !h.isBlank())
                        .map(String::trim)
                        .toList();
        if (nonBlankHosts.isEmpty()) {
            log.error("reCAPTCHA đang bật nhưng thiếu RECAPTCHA_ALLOWED_HOSTNAMES");
            throw new IllegalStateException("Hệ thống xác minh reCAPTCHA chưa cấu hình hostname hợp lệ");
        }

        if (token == null || token.isBlank()) {
            throw new IllegalArgumentException("Thiếu mã xác minh reCAPTCHA");
        }

        MultiValueMap<String, String> formData = new LinkedMultiValueMap<>();
        formData.add("secret", config.secretKey());
        formData.add("response", token);

        SiteverifyResponse response;
        try {
            response = restClient.post()
                    .uri(SITEVERIFY_URL)
                    .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .body(formData)
                    .retrieve()
                    .body(SiteverifyResponse.class);
        } catch (RestClientException ex) {
            log.warn("Lỗi kết nối Google reCAPTCHA Siteverify: {}", ex.getMessage());
            throw new IllegalArgumentException("Không thể xác minh reCAPTCHA, vui lòng thử lại");
        }

        if (response == null || !Boolean.TRUE.equals(response.success())) {
            log.warn("Xác minh reCAPTCHA thất bại (success=false)");
            throw new IllegalArgumentException("Xác minh reCAPTCHA không hợp lệ");
        }

        if (expectedAction != null && !expectedAction.equals(response.action())) {
            log.warn("Xác minh reCAPTCHA sai action: expected={}, actual={}", expectedAction, response.action());
            throw new IllegalArgumentException("Xác minh reCAPTCHA không khớp hành động");
        }

        String actualHost = response.hostname();
        boolean matched = actualHost != null && nonBlankHosts.stream()
                .anyMatch(allowed -> allowed.equalsIgnoreCase(actualHost));
        if (!matched) {
            log.warn("Xác minh reCAPTCHA sai hostname: actual={}", actualHost);
            throw new IllegalArgumentException("Xác minh reCAPTCHA không hợp lệ cho tên miền này");
        }

        BigDecimal score = response.score();
        BigDecimal minScore = BigDecimal.valueOf(config.minScore());
        if (score == null || score.compareTo(minScore) < 0) {
            log.warn("Xác minh reCAPTCHA có score thấp: score={}, minScore={}", score, minScore);
            throw new IllegalArgumentException("Yêu cầu không vượt qua kiểm tra bảo mật reCAPTCHA");
        }

        return Optional.of(score.setScale(2, RoundingMode.HALF_UP));
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record SiteverifyResponse(
            Boolean success,
            BigDecimal score,
            String action,
            String hostname,
            @JsonProperty("error-codes") List<String> errorCodes
    ) {
    }
}
