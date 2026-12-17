package com.cxshield.backend.reward;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import com.cxshield.backend.reward.ThankYouSender.SendOutcome;

class DemoThankYouSenderTest {

	@Test
	void sendsRealSmsWhenConfiguredAndReturnsSentOrFailed() {
		RestClient.Builder builder = RestClient.builder();
		MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
		DemoThankYouSender sender = new DemoThankYouSender("", "", "",
				"sms-key-1", "https://sms.example.com/send", "CXShield", builder);

		server.expect(requestTo("https://sms.example.com/send"))
				.andExpect(method(HttpMethod.POST))
				.andExpect(header("Authorization", "Bearer sms-key-1"))
				.andRespond(withSuccess("{\"id\":\"sms-99\"}", MediaType.APPLICATION_JSON));

		SendOutcome ok = sender.send("SMS", "0901234567", "Cam on", "CX-1");
		assertThat(ok.status()).isEqualTo("SENT");
		assertThat(ok.simulated()).isFalse();
		assertThat(ok.providerMsgId()).isEqualTo("sms-99");
		server.verify();

		server.reset();
		server.expect(requestTo("https://sms.example.com/send"))
				.andRespond(withServerError());

		SendOutcome err = sender.send("SMS", "0901234567", "Cam on", "CX-1");
		assertThat(err.status()).isEqualTo("FAILED");
		assertThat(err.simulated()).isFalse();
	}

	@Test
	void sendsRealZaloZnsWhenConfigured() {
		RestClient.Builder builder = RestClient.builder();
		MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
		DemoThankYouSender sender = new DemoThankYouSender(
				"zns-token-1", "https://zns.example.com/message/template", "tpl-123",
				"", "", "CXShield", builder);

		server.expect(requestTo("https://zns.example.com/message/template"))
				.andExpect(method(HttpMethod.POST))
				.andExpect(header("access_token", "zns-token-1"))
				.andRespond(withSuccess("{\"error\":0,\"data\":{\"msg_id\":\"zns-msg-7\"}}",
						MediaType.APPLICATION_JSON));

		SendOutcome ok = sender.send("ZALO", "0901234567", "Cam on", "CX-2");
		assertThat(ok.status()).isEqualTo("SENT");
		assertThat(ok.simulated()).isFalse();
		assertThat(ok.providerMsgId()).isEqualTo("zns-msg-7");
		server.verify();
	}

}
