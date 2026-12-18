package com.cxshield.backend.urgent;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import org.junit.jupiter.api.Test;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

class UrgentMessengerTest {

	@Test
	void flashSmsPostsJsonWithBearerKey() {
		RestClient.Builder builder = RestClient.builder();
		MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
		UrgentMessenger messenger = new UrgentMessenger("https://sms.test/send", "k1", "CXS", "", "", builder);
		server.expect(requestTo("https://sms.test/send"))
			.andExpect(header("Authorization", "Bearer k1"))
			.andExpect(content().json("{\"to\":\"0901111222\",\"from\":\"CXS\",\"content\":\"Khẩn\",\"flash\":true}"))
			.andRespond(withSuccess());

		messenger.sendFlashSms("0901111222", "Khẩn");

		server.verify();
		assertThat(messenger.smsConfigured()).isTrue();
		assertThat(messenger.voiceConfigured()).isFalse();
	}

	@Test
	void callPostsMessageAndProviderErrorBecomesSendException() {
		RestClient.Builder builder = RestClient.builder();
		MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
		UrgentMessenger messenger = new UrgentMessenger("", "", "", "https://voice.test/call", "v1", builder);
		server.expect(requestTo("https://voice.test/call"))
			.andExpect(content().json("{\"to\":\"0901111222\",\"message\":\"Alo\",\"language\":\"vi-VN\"}"))
			.andRespond(withServerError());

		assertThatThrownBy(() -> messenger.call("0901111222", "Alo"))
			.isInstanceOf(UrgentMessenger.SendException.class)
			.hasMessageContaining("Không gửi được cuộc gọi");
	}

	@Test
	void missingKeysAreReportedNotFaked() {
		UrgentMessenger messenger = new UrgentMessenger("", "", "", "", "", RestClient.builder());

		assertThatThrownBy(() -> messenger.sendFlashSms("0901111222", "x"))
			.hasMessageContaining("SMS_API_URL");
		assertThatThrownBy(() -> messenger.call("0901111222", "x"))
			.hasMessageContaining("VOICE_API_URL");
	}

}
