package com.cxshield.backend.pos;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.util.UriComponentsBuilder;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * Gọi KiotViet Public API (E10.1): lấy access token (client_credentials), danh sách chi nhánh, hoá đơn,
 * thông tin khách hàng và đăng ký / huỷ webhook {@code invoice.update}.
 * Địa chỉ API cấu hình qua {@code cxshield.pos.kiotviet.*}, mặc định là địa chỉ chính thức.
 */
@Component
public class KiotVietClient {

	static final String WEBHOOK_TYPE = "invoice.update";
	static final int MAX_PAGE_SIZE = 100;

	private static final ObjectMapper JSON = new ObjectMapper();
	private static final DateTimeFormatter API_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss")
			.withZone(PosPayloadMapper.DEFAULT_ZONE);

	private final RestClient restClient;
	private final String tokenUrl;
	private final String apiUrl;
	private final Clock clock;
	private final Map<String, CachedToken> tokens = new ConcurrentHashMap<>();

	@Autowired
	public KiotVietClient(@Value("${cxshield.pos.kiotviet.token-url:https://id.kiotviet.vn/connect/token}") String tokenUrl,
			@Value("${cxshield.pos.kiotviet.api-url:https://public.kiotapi.com}") String apiUrl) {
		this(defaultRestClient(), tokenUrl, apiUrl, Clock.systemUTC());
	}

	KiotVietClient(RestClient restClient, String tokenUrl, String apiUrl, Clock clock) {
		this.restClient = restClient;
		this.tokenUrl = tokenUrl;
		this.apiUrl = apiUrl.endsWith("/") ? apiUrl.substring(0, apiUrl.length() - 1) : apiUrl;
		this.clock = clock;
	}

	/** Thông tin đăng nhập một gian hàng KiotViet. */
	public record Credentials(String retailer, String clientId, String clientSecret) {
	}

	public record ExternalBranch(String id, String name) {
	}

	/** Một trang hoá đơn: tổng số và danh sách hoá đơn dạng JSON. */
	public record InvoicePage(int total, List<JsonNode> data) {
	}

	/** Lỗi khi gọi KiotViet, kèm thông điệp tiếng Việt hiển thị cho chủ cơ sở. */
	public static class KiotVietException extends RuntimeException {

		private static final long serialVersionUID = 1L;

		public KiotVietException(String message) {
			super(message);
		}

	}

	public String accessToken(Credentials credentials) {
		String cacheKey = credentials.clientId() + ":" + sha256(credentials.clientSecret());
		CachedToken cached = tokens.get(cacheKey);
		Instant now = clock.instant();
		if (cached != null && cached.expiresAt().isAfter(now.plusSeconds(60))) {
			return cached.value();
		}
		MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
		form.add("scopes", "PublicApi.Access");
		form.add("grant_type", "client_credentials");
		form.add("client_id", credentials.clientId());
		form.add("client_secret", credentials.clientSecret());
		JsonNode body;
		try {
			body = readJson(restClient.post()
					.uri(URI.create(tokenUrl))
					.contentType(MediaType.APPLICATION_FORM_URLENCODED)
					.body(form)
					.retrieve()
					.body(String.class));
		}
		catch (RestClientResponseException ex) {
			throw new KiotVietException(ex.getStatusCode().value() == 400 || ex.getStatusCode().value() == 401
					? "KiotViet từ chối Client ID / Client Secret. Kiểm tra lại thông tin kết nối API trong KiotViet."
					: "KiotViet trả lỗi " + ex.getStatusCode().value() + " khi lấy token.");
		}
		catch (RestClientException ex) {
			throw new KiotVietException("Không kết nối được máy chủ xác thực KiotViet: " + ex.getMessage());
		}
		String token = body.path("access_token").asText(null);
		if (token == null || token.isBlank()) {
			throw new KiotVietException("KiotViet không trả access_token.");
		}
		long expiresIn = body.path("expires_in").asLong(3600);
		tokens.put(cacheKey, new CachedToken(token, now.plusSeconds(expiresIn)));
		return token;
	}

	public List<ExternalBranch> listBranches(Credentials credentials) {
		JsonNode body = get(credentials, apiUrl + "/branches?pageSize=" + MAX_PAGE_SIZE);
		List<ExternalBranch> branches = new ArrayList<>();
		for (JsonNode item : body.path("data")) {
			branches.add(new ExternalBranch(item.path("id").asText(), item.path("branchName").asText(
					item.path("name").asText(""))));
		}
		return branches;
	}

	/** Hoá đơn sửa đổi từ {@code lastModifiedFrom}, có thể lọc theo chi nhánh KiotViet. */
	public InvoicePage listInvoices(Credentials credentials, Instant lastModifiedFrom, String externalBranchId,
			int currentItem, int pageSize) {
		UriComponentsBuilder uri = UriComponentsBuilder.fromUriString(apiUrl + "/invoices")
				.queryParam("pageSize", Math.max(1, Math.min(pageSize, MAX_PAGE_SIZE)))
				.queryParam("currentItem", Math.max(0, currentItem))
				.queryParam("orderBy", "modifiedDate")
				.queryParam("orderDirection", "Asc")
				.queryParam("includeInvoiceDelivery", true);
		if (lastModifiedFrom != null) {
			uri.queryParam("lastModifiedFrom", API_TIME.format(lastModifiedFrom));
		}
		if (externalBranchId != null && !externalBranchId.isBlank()) {
			uri.queryParam("branchIds", externalBranchId.trim());
		}
		JsonNode body = get(credentials, uri.build().toUriString());
		List<JsonNode> data = new ArrayList<>();
		body.path("data").forEach(data::add);
		return new InvoicePage(body.path("total").asInt(data.size()), data);
	}

	/** SĐT liên hệ của khách theo mã khách KiotViet; null khi không có. */
	public String customerPhone(Credentials credentials, String customerCode) {
		if (customerCode == null || customerCode.isBlank()) {
			return null;
		}
		JsonNode body = get(credentials, UriComponentsBuilder.fromUriString(apiUrl + "/customers/code/{code}")
				.buildAndExpand(customerCode.trim()).encode().toUriString());
		String phone = body.path("contactNumber").asText(null);
		return phone == null || phone.isBlank() ? null : phone;
	}

	/** Đăng ký webhook invoice.update trỏ về {@code url}; trả id webhook bên KiotViet. */
	public String registerWebhook(Credentials credentials, String url, String secret, String description) {
		Map<String, Object> webhook = new LinkedHashMap<>();
		webhook.put("Type", WEBHOOK_TYPE);
		webhook.put("Url", url);
		webhook.put("IsActive", true);
		webhook.put("Description", description);
		webhook.put("Secret", secret);
		JsonNode body;
		try {
			body = send(credentials, Map.of("Webhook", webhook));
		}
		catch (KiotVietException wrapped) {
			// Một số phiên bản API nhận trực tiếp đối tượng webhook (không bọc trong "Webhook").
			body = send(credentials, webhook);
		}
		String id = body.path("id").asText(body.path("Id").asText(null));
		if (id == null || id.isBlank()) {
			throw new KiotVietException("KiotViet không trả id webhook sau khi đăng ký.");
		}
		return id;
	}

	public void deleteWebhook(Credentials credentials, String webhookId) {
		try {
			restClient.delete()
					.uri(URI.create(apiUrl + "/webhooks/" + webhookId))
					.headers(headers -> authorize(headers, credentials))
					.retrieve()
					.toBodilessEntity();
		}
		catch (RestClientResponseException ex) {
			if (ex.getStatusCode().value() != 404) {
				throw new KiotVietException("Huỷ webhook KiotViet thất bại (HTTP " + ex.getStatusCode().value() + ").");
			}
		}
		catch (RestClientException ex) {
			throw new KiotVietException("Không kết nối được KiotViet: " + ex.getMessage());
		}
	}

	private JsonNode send(Credentials credentials, Object payload) {
		try {
			return readJson(restClient.post()
					.uri(URI.create(apiUrl + "/webhooks"))
					.headers(headers -> authorize(headers, credentials))
					.contentType(MediaType.APPLICATION_JSON)
					.body(JSON.writeValueAsString(payload))
					.retrieve()
					.body(String.class));
		}
		catch (RestClientResponseException ex) {
			throw new KiotVietException(describe(ex.getStatusCode(), ex.getResponseBodyAsString()));
		}
		catch (RestClientException | com.fasterxml.jackson.core.JsonProcessingException ex) {
			throw new KiotVietException("Không kết nối được KiotViet: " + ex.getMessage());
		}
	}

	private JsonNode get(Credentials credentials, String url) {
		try {
			return readJson(restClient.get()
					.uri(URI.create(url))
					.headers(headers -> authorize(headers, credentials))
					.accept(MediaType.APPLICATION_JSON)
					.retrieve()
					.body(String.class));
		}
		catch (RestClientResponseException ex) {
			if (ex.getStatusCode().value() == 401) {
				tokens.clear();
			}
			throw new KiotVietException(describe(ex.getStatusCode(), ex.getResponseBodyAsString()));
		}
		catch (RestClientException ex) {
			throw new KiotVietException("Không kết nối được KiotViet: " + ex.getMessage());
		}
	}

	private void authorize(org.springframework.http.HttpHeaders headers, Credentials credentials) {
		headers.set("Retailer", credentials.retailer());
		headers.setBearerAuth(accessToken(credentials));
	}

	private static String describe(HttpStatusCode status, String body) {
		int code = status.value();
		String detail = body == null ? "" : body.length() > 200 ? body.substring(0, 200) : body;
		return switch (code) {
			case 401 -> "KiotViet từ chối quyền truy cập (sai tên gian hàng hoặc token hết hạn).";
			case 403 -> "Tài khoản KiotViet không có quyền với API này.";
			case 404 -> "Không tìm thấy dữ liệu trên KiotViet (kiểm tra tên gian hàng).";
			case 429 -> "KiotViet giới hạn số lần gọi API, thử lại sau ít phút.";
			default -> "KiotViet trả lỗi HTTP " + code + (detail.isBlank() ? "" : ": " + detail);
		};
	}

	private static JsonNode readJson(String text) {
		if (text == null || text.isBlank()) {
			return JSON.createObjectNode();
		}
		try {
			return JSON.readTree(text);
		}
		catch (com.fasterxml.jackson.core.JsonProcessingException ex) {
			throw new KiotVietException("KiotViet trả dữ liệu không phải JSON.");
		}
	}

	private static String sha256(String value) {
		try {
			return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
					.digest((value == null ? "" : value).getBytes(StandardCharsets.UTF_8)));
		}
		catch (java.security.NoSuchAlgorithmException ex) {
			throw new IllegalStateException(ex);
		}
	}

	private static RestClient defaultRestClient() {
		SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
		factory.setConnectTimeout(Duration.ofSeconds(5));
		factory.setReadTimeout(Duration.ofSeconds(15));
		return RestClient.builder().requestFactory(factory).build();
	}

	private record CachedToken(String value, Instant expiresAt) {
	}

}
