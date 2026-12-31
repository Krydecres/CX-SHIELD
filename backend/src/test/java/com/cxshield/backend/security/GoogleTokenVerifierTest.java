package com.cxshield.backend.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withBadRequest;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import com.cxshield.backend.common.ApiException;

class GoogleTokenVerifierTest {

	private final RestClient.Builder builder = RestClient.builder();
	private final MockRestServiceServer google = MockRestServiceServer.bindTo(builder).build();
	private final GoogleTokenVerifier verifier = new GoogleTokenVerifier("111-web.apps.example", builder);

	private void answer(String url, String json) {
		google.expect(requestTo(containsString(url))).andRespond(withSuccess(json, MediaType.APPLICATION_JSON));
	}

	private void assertRejected(String idToken, String accessToken) {
		assertThatThrownBy(() -> verifier.verify(idToken, accessToken)).isInstanceOfSatisfying(ApiException.class,
				ex -> assertThat(ex.getCode()).isEqualTo("INVALID_GOOGLE_TOKEN"));
	}

	@Test
	void acceptsAccessTokenOfAnyClientInSameGoogleProject() {
		answer("tokeninfo?access_token=", "{\"aud\":\"111-android.apps.example\",\"email\":\"a@example.com\",\"email_verified\":\"true\"}");
		answer("userinfo", "{\"email\":\"a@example.com\",\"email_verified\":true,\"name\":\"Lan\"}");

		assertThat(verifier.verify(null, "t")).isEqualTo(new GoogleTokenVerifier.GoogleUser("a@example.com", "Lan"));
	}

	@Test
	void rejectsTokenOfAnotherApp() {
		answer("tokeninfo?id_token=", "{\"aud\":\"1112-web.apps.example\",\"email\":\"a@example.com\",\"email_verified\":\"true\"}");
		assertRejected("t", null);
	}

	@Test
	void rejectsExpiredToken() {
		google.expect(requestTo(containsString("tokeninfo"))).andRespond(withBadRequest());
		assertRejected("t", null);
	}

}
