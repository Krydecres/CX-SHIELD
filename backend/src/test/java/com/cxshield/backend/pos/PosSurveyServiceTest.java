package com.cxshield.backend.pos;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import com.cxshield.backend.account.AccountRepository;
import com.cxshield.backend.account.AccountRepository.BranchRow;
import com.cxshield.backend.account.AccountRepository.MembershipRow;
import com.cxshield.backend.account.AccountRepository.RoleRef;
import com.cxshield.backend.common.ApiException;
import com.cxshield.backend.common.BranchAccessGuard;
import com.cxshield.backend.pos.PosIntegrationRepository.IntegrationRow;
import com.cxshield.backend.pos.PosSurveyRepository.BillRow;
import com.cxshield.backend.pos.PosSurveyRepository.BrandRow;
import com.cxshield.backend.pos.PosSurveyRepository.SettingsRow;
import com.cxshield.backend.pos.PosSurveyRepository.TransactionRef;
import com.cxshield.backend.pos.PosSurveyService.BillSession;
import com.cxshield.backend.pos.PosSurveyService.SurveySettingsRequest;
import com.cxshield.backend.pos.PosSurveyService.SurveySettingsResponse;

class PosSurveyServiceTest {

	private static final String TOKEN = "t";
	private static final Instant NOW = Instant.parse("2026-12-17T03:00:00Z");
	private final UUID userId = UUID.randomUUID();
	private final UUID businessId = UUID.randomUUID();
	private final UUID branchId = UUID.randomUUID();
	private final UUID integrationId = UUID.randomUUID();
	private final UUID qrId = UUID.randomUUID();
	private final UUID txId = UUID.randomUUID();

	private AccountRepository accounts;
	private PosIntegrationRepository integrations;
	private PosSurveyRepository repository;
	private PosSurveyService service;

	@BeforeEach
	void setUp() {
		accounts = mock(AccountRepository.class);
		integrations = mock(PosIntegrationRepository.class);
		repository = mock(PosSurveyRepository.class);
		service = new PosSurveyService(new BranchAccessGuard(accounts), integrations, repository,
				"https://app.cxshield.vn/", true, false, new SecureRandom(), Clock.fixed(NOW, ZoneOffset.UTC));
		role("OWNER");
		when(accounts.findBranches(TOKEN, businessId)).thenReturn(
				List.of(new BranchRow(branchId, businessId, "CN01", "Q1", null, null, "ACTIVE", null)));
		when(integrations.findById(branchId, integrationId)).thenReturn(Optional.of(integration()));
		when(repository.findBrand(integrationId)).thenReturn(Optional.of(new BrandRow("Phở Demo", "Quận 1")));
	}

	private void role(String role) {
		when(accounts.findActiveMemberships(TOKEN, userId))
			.thenReturn(List.of(new MembershipRow(UUID.randomUUID(), businessId, "ACTIVE", new RoleRef(role), null)));
	}

	private IntegrationRow integration() {
		return new IntegrationRow(integrationId, branchId, businessId, "KIOTVIET", "Quầy chính", null, null, null,
				Map.of(), "CONNECTED", null, NOW, NOW, null, null, "h", "cxpos_x", null, null, null, null);
	}

	private void settings(String mode, int delay) {
		when(repository.findSettings(integrationId))
			.thenReturn(Optional.of(new SettingsRow(integrationId, mode, delay, true, null, "abcd2345", qrId)));
	}

	@Test
	void firstReadCreatesBillPrefixAndQrCode() {
		when(repository.findSettings(integrationId)).thenReturn(Optional.empty());
		when(repository.createBillQrCode(eq(branchId), anyString(), anyString())).thenReturn(qrId);

		SurveySettingsResponse response = service.get(TOKEN, userId, businessId, branchId, integrationId);

		@SuppressWarnings("unchecked")
		ArgumentCaptor<Map<String, Object>> captor = ArgumentCaptor.forClass(Map.class);
		verify(repository).insertSettings(captor.capture());
		String prefix = (String) captor.getValue().get("bill_prefix");
		assertThat(prefix).hasSize(8).matches("[a-z2-9]+");
		assertThat(captor.getValue()).containsEntry("bill_qr_code_id", qrId);
		assertThat(response.surveyMode()).isEqualTo("BILL_QR");
		assertThat(response.billUrlPattern()).isEqualTo("https://app.cxshield.vn/s/" + prefix + ".{MÃ_HOÁ_ĐƠN}");
		assertThat(response.sampleUrl()).isEqualTo("https://app.cxshield.vn/s/" + prefix + ".HD000001");
		assertThat(response.znsConfigured()).isTrue();
		assertThat(response.smsConfigured()).isFalse();
	}

	@Test
	void saveValidatesModeDelayAndTemplate() {
		settings("BILL_QR", 0);

		assertThatThrownBy(() -> service.save(TOKEN, userId, businessId, branchId, integrationId,
				new SurveySettingsRequest("EMAIL", 0, true, null)))
			.isInstanceOf(ApiException.class).hasMessageContaining("Hình thức");
		assertThatThrownBy(() -> service.save(TOKEN, userId, businessId, branchId, integrationId,
				new SurveySettingsRequest("ZNS", 2000, true, null)))
			.isInstanceOf(ApiException.class).hasMessageContaining("1440");
		assertThatThrownBy(() -> service.save(TOKEN, userId, businessId, branchId, integrationId,
				new SurveySettingsRequest("ZNS", 5, true, "Cảm ơn bạn")))
			.isInstanceOf(ApiException.class).hasMessageContaining("{link}");

		service.save(TOKEN, userId, businessId, branchId, integrationId,
				new SurveySettingsRequest("both", 15, false, "Mời {customer} đánh giá: {link}"));

		@SuppressWarnings("unchecked")
		ArgumentCaptor<Map<String, Object>> captor = ArgumentCaptor.forClass(Map.class);
		verify(repository).updateSettings(eq(integrationId), captor.capture());
		assertThat(captor.getValue()).containsEntry("survey_mode", "BOTH").containsEntry("delay_minutes", 15)
			.containsEntry("sms_fallback", false);
	}

	@Test
	void cashierCannotConfigure() {
		role("CASHIER");

		assertThatThrownBy(() -> service.get(TOKEN, userId, businessId, branchId, integrationId))
			.isInstanceOf(ApiException.class).hasMessageContaining("Chỉ Chủ cơ sở");
		verify(repository, never()).updateSettings(any(), anyMap());
	}

	@Test
	void invoiceWithPhoneEnqueuesZnsOnceWithDelay() {
		settings("ZNS", 10);
		when(repository.findTransaction(integrationId, "HD01")).thenReturn(Optional.of(new TransactionRef(txId, null)));
		UUID customerId = UUID.randomUUID();
		when(repository.findOrCreateCustomer(businessId, "0912345678", "Chị Lan")).thenReturn(customerId);

		service.onInvoiceSaved(integration(), "HD01", "0912345678", "Chị Lan", NOW.minusSeconds(60));

		ArgumentCaptor<String> content = ArgumentCaptor.forClass(String.class);
		verify(repository).enqueueMessage(eq(customerId), eq(txId), eq("ZALO"), content.capture(),
				eq(NOW.minusSeconds(60).plusSeconds(600)), eq(true));
		assertThat(content.getValue()).startsWith("Phở Demo cảm ơn bạn đã ghé Quận 1")
			.endsWith("https://app.cxshield.vn/s/abcd2345.HD01");
		verify(repository).markTransaction(txId, "ZALO", "SCHEDULED");
	}

	@Test
	void noMessageWhenBillQrOnlyNoPhoneOrAlreadyScheduled() {
		settings("BILL_QR", 0);
		service.onInvoiceSaved(integration(), "HD01", "0912345678", null, NOW);

		settings("BOTH", 0);
		service.onInvoiceSaved(integration(), "HD02", null, null, NOW);
		when(repository.findTransaction(integrationId, "HD03"))
			.thenReturn(Optional.of(new TransactionRef(txId, "SCHEDULED")));
		service.onInvoiceSaved(integration(), "HD03", "0912345678", null, NOW);

		verify(repository, never()).enqueueMessage(any(), any(), anyString(), anyString(), any(), anyBoolean());
	}

	@Test
	void resolvesBillCodeAndMarksOpened() {
		when(repository.findBill("abcd2345", "HD01")).thenReturn(Optional.of(
				new BillRow(integrationId, qrId, "BOTH", branchId, businessId, "bill-abcd2345", txId, "B05")));

		Optional<BillSession> session = service.resolveBillCode("ABCD2345.HD01");

		assertThat(session).isPresent();
		assertThat(session.get().transactionId()).isEqualTo(txId);
		assertThat(session.get().qrCodeId()).isEqualTo(qrId);
		assertThat(session.get().tableCode()).isEqualTo("B05");
		verify(repository).markTransaction(txId, null, "OPENED");
	}

	@Test
	void unknownDisabledOrMalformedBillCodeIsIgnored() {
		when(repository.findBill("abcd2345", "HD09")).thenReturn(Optional.of(
				new BillRow(integrationId, qrId, "NONE", branchId, businessId, "bill-abcd2345", null, null)));

		assertThat(service.resolveBillCode("abcd2345.HD09")).isEmpty();
		assertThat(service.resolveBillCode("zzzz9999.HD01")).isEmpty();
		assertThat(service.resolveBillCode("MC-B04")).isEmpty();
		assertThat(service.resolveBillCode("abc.HD01")).isEmpty();
		assertThat(service.resolveBillCode("abcd2345.")).isEmpty();
	}

	@Test
	void renderReplacesPlaceholders() {
		String text = PosSurveyService.render("Chào {customer}, {brand} – {branch} – {invoice}: {link}",
				new BrandRow("Phở Demo", "Q1"), null, "HD9", "https://x/s/a.HD9");
		assertThat(text).isEqualTo("Chào quý khách, Phở Demo – Q1 – HD9: https://x/s/a.HD9");
	}

}
