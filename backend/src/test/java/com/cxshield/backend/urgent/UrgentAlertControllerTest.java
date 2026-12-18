package com.cxshield.backend.urgent;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.cxshield.backend.urgent.UrgentAlertService.UrgentSettings;

@SpringBootTest
@AutoConfigureMockMvc
class UrgentAlertControllerTest {

	private static final UUID BUSINESS = UUID.fromString("11111111-1111-1111-1111-111111111111");
	private static final UUID BRANCH = UUID.fromString("22222222-2222-2222-2222-222222222222");
	private static final UUID USER = UUID.fromString("33333333-3333-3333-3333-333333333333");

	@Autowired
	private MockMvc mockMvc;

	@MockitoBean
	private UrgentAlertService service;

	@Test
	void saveSettingsAcceptsOnlyEditableFields() throws Exception {
		when(service.saveSettings(any(), eq(USER), eq(BUSINESS), eq(BRANCH), any()))
			.thenReturn(new UrgentSettings(true, List.of("0901234567"), true, false, true, true, false, false));

		mockMvc.perform(put("/api/v1/businesses/{b}/branches/{br}/urgent-alerts/settings", BUSINESS, BRANCH)
				.with(jwt().jwt(j -> j.subject(USER.toString())))
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"enabled":true,"phones":["0901234567"],"smsFlash":true,"voiceCall":false,
						 "onUrgentCallback":true,"onCrisis":true}
						"""))
			.andExpect(status().isOk());

		ArgumentCaptor<UrgentSettings> captor = ArgumentCaptor.forClass(UrgentSettings.class);
		verify(service).saveSettings(any(), eq(USER), eq(BUSINESS), eq(BRANCH), captor.capture());
		assertThat(captor.getValue().enabled()).isTrue();
		assertThat(captor.getValue().phones()).containsExactly("0901234567");
	}

	@Test
	void saveSettingsStillAcceptsReadOnlyFieldsFromOldClients() throws Exception {
		when(service.saveSettings(any(), eq(USER), eq(BUSINESS), eq(BRANCH), any()))
			.thenReturn(new UrgentSettings(false, List.of(), true, false, true, true, false, false));

		mockMvc.perform(put("/api/v1/businesses/{b}/branches/{br}/urgent-alerts/settings", BUSINESS, BRANCH)
				.with(jwt().jwt(j -> j.subject(USER.toString())))
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"enabled":false,"phones":[],"smsFlash":true,"voiceCall":false,"onUrgentCallback":true,
						 "onCrisis":true,"smsConfigured":true,"voiceConfigured":true}
						"""))
			.andExpect(status().isOk());
	}

}
