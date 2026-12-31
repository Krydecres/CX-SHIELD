package com.cxshield.backend.pos;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.ExpectedCount;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import com.cxshield.backend.pos.KiotVietClient.Credentials;
import com.cxshield.backend.pos.KiotVietClient.InvoicePage;
import com.cxshield.backend.pos.KiotVietClient.KiotVietException;

class KiotVietClientTest {

	private static final String TOKEN_URL = "https://id.example/connect/token";
	private static final String API = "https://api.example";
	private static final Credentials SHOP = new Credentials("shop", "cid", "secret");

	private MockRestServiceServer server;
	private KiotVietClient client;

	@BeforeEach
	void setUp() {
		RestClient.Builder builder = RestClient.builder();
		server = MockRestServiceServer.bindTo(builder).build();
		client = new KiotVietClient(builder.build(), TOKEN_URL, API + "/",
				Clock.fixed(Instant.parse("2026-12-17T03:00:00Z"), ZoneOffset.UTC));
	}

	private void expectToken() {
		server.expect(ExpectedCount.once(), requestTo(TOKEN_URL))
				.andExpect(method(HttpMethod.POST))
				.andExpect(content().string(org.hamcrest.Matchers.containsString("grant_type=client_credentials")))
				.andExpect(content().string(org.hamcrest.Matchers.containsString("scopes=PublicApi.Access")))
				.andRespond(withSuccess("{\"access_token\":\"tok-1\",\"expires_in\":86400}", MediaType.APPLICATION_JSON));
	}

	@Test
	void listInvoicesSendsRetailerHeaderAndCachesToken() {
		expectToken();
		server.expect(requestTo(org.hamcrest.Matchers.startsWith(API + "/invoices?pageSize=100&currentItem=0")))
				.andExpect(header("Retailer", "shop"))
				.andExpect(header("Authorization", "Bearer tok-1"))
				.andExpect(requestTo(org.hamcrest.Matchers.containsString("lastModifiedFrom=2026-12-17T08:00:00")))
				.andExpect(requestTo(org.hamcrest.Matchers.containsString("branchIds=15")))
				.andRespond(withSuccess("{\"total\":1,\"pageSize\":100,\"data\":[{\"code\":\"HD1\"}]}",
						MediaType.APPLICATION_JSON));
		server.expect(requestTo(API + "/branches?pageSize=100"))
				.andExpect(header("Authorization", "Bearer tok-1"))
				.andRespond(withSuccess("{\"data\":[{\"id\":15,\"branchName\":\"Quận 1\"}]}", MediaType.APPLICATION_JSON));

		InvoicePage page = client.listInvoices(SHOP, Instant.parse("2026-12-17T01:00:00Z"), "15", 0, 500);
		var branches = client.listBranches(SHOP);

		assertThat(page.total()).isEqualTo(1);
		assertThat(page.data()).singleElement().satisfies(node -> assertThat(node.path("code").asText()).isEqualTo("HD1"));
		assertThat(branches).singleElement().satisfies(b -> {
			assertThat(b.id()).isEqualTo("15");
			assertThat(b.name()).isEqualTo("Quận 1");
		});
		server.verify();
	}

	@Test
	void wrongCredentialsGiveVietnameseMessage() {
		server.expect(requestTo(TOKEN_URL)).andRespond(withStatus(HttpStatus.BAD_REQUEST));

		assertThatThrownBy(() -> client.accessToken(SHOP))
				.isInstanceOf(KiotVietException.class)
				.hasMessageContaining("Client ID");
	}

	@Test
	void registerWebhookFallsBackToUnwrappedBody() {
		expectToken();
		server.expect(requestTo(API + "/webhooks"))
				.andExpect(content().string(org.hamcrest.Matchers.containsString("\"Webhook\"")))
				.andRespond(withStatus(HttpStatus.BAD_REQUEST));
		server.expect(requestTo(API + "/webhooks"))
				.andExpect(content().string(org.hamcrest.Matchers.containsString("\"Type\":\"invoice.update\"")))
				.andRespond(withSuccess("{\"id\":4242}", MediaType.APPLICATION_JSON));

		assertThat(client.registerWebhook(SHOP, "https://x/y", "c2VjcmV0", "CX")).isEqualTo("4242");
		server.verify();
	}

	@Test
	void customerPhoneAndRateLimitMessage() {
		expectToken();
		server.expect(requestTo(API + "/customers/code/KH01"))
				.andRespond(withSuccess("{\"code\":\"KH01\",\"contactNumber\":\"0912345678\"}", MediaType.APPLICATION_JSON));
		server.expect(requestTo(API + "/customers/code/KH02"))
				.andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS));

		assertThat(client.customerPhone(SHOP, "KH01")).isEqualTo("0912345678");
		assertThat(client.customerPhone(SHOP, " ")).isNull();
		assertThatThrownBy(() -> client.customerPhone(SHOP, "KH02"))
				.isInstanceOf(KiotVietException.class)
				.hasMessageContaining("giới hạn");
	}

	@Test
	void deleteWebhookIgnoresNotFound() {
		expectToken();
		server.expect(requestTo(API + "/webhooks/9")).andExpect(method(HttpMethod.DELETE))
				.andRespond(withStatus(HttpStatus.NOT_FOUND));

		client.deleteWebhook(SHOP, "9");
		server.verify();
	}

}
