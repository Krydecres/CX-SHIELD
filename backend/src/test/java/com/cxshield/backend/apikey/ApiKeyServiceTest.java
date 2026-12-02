package com.cxshield.backend.apikey;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mock.web.MockHttpServletRequest;

import com.cxshield.backend.account.AccountRepository;
import com.cxshield.backend.account.AccountRepository.BranchRow;
import com.cxshield.backend.apikey.ApiKeyRepository.ApiKeyRow;
import com.cxshield.backend.apikey.ApiKeyRepository.CustomerExportRow;
import com.cxshield.backend.apikey.ApiKeyRepository.FeedbackExportRow;
import com.cxshield.backend.apikey.dto.ApiKeyDtos.ApiKeyResponse;
import com.cxshield.backend.apikey.dto.ApiKeyDtos.CreateApiKeyRequest;
import com.cxshield.backend.apikey.dto.ApiKeyDtos.CreateApiKeyResponse;
import com.cxshield.backend.apikey.dto.ApiKeyDtos.ExternalCustomerDto;
import com.cxshield.backend.apikey.dto.ApiKeyDtos.ExternalReviewDto;
import com.cxshield.backend.apikey.dto.ApiKeyDtos.PagedResponse;
import com.cxshield.backend.common.ApiException;

class ApiKeyServiceTest {

	private static final Instant FIXED_NOW = Instant.parse("2026-12-02T01:00:00Z");

	private AccountRepository accountRepository;
	private ApiKeyRepository apiKeyRepository;
	private ApiKeyService service;
	private ExternalIntegrationController externalController;

	private final UUID userId = UUID.randomUUID();
	private final UUID businessId = UUID.randomUUID();
	private final UUID branchId = UUID.randomUUID();

	@BeforeEach
	void setUp() {
		accountRepository = mock(AccountRepository.class);
		apiKeyRepository = mock(ApiKeyRepository.class);
		service = new ApiKeyService(accountRepository, apiKeyRepository, new SecureRandom(),
				Clock.fixed(FIXED_NOW, ZoneOffset.UTC));
		externalController = new ExternalIntegrationController(service);

		when(accountRepository.findBranches("jwt", businessId))
				.thenReturn(List.of(new BranchRow(branchId, businessId, "Chi nhánh 1", "cn-1", "HCM", null, "ACTIVE", null)));
	}

	@Test
	void createKey_hashesKeyAndReturnsPlainKeyOnce() {
		UUID keyId = UUID.randomUUID();
		when(apiKeyRepository.insertApiKey(eq(businessId), eq(branchId), eq("CRM Sync"), anyString(), anyString(),
				eq(userId), eq(FIXED_NOW)))
				.thenAnswer(inv -> new ApiKeyRow(keyId, businessId, branchId, inv.getArgument(2), inv.getArgument(3),
						inv.getArgument(4), "ACTIVE", null, userId, FIXED_NOW, null));

		CreateApiKeyResponse response = service.createKey("jwt", userId, businessId, branchId,
				new CreateApiKeyRequest("CRM Sync"));

		assertThat(response.plainKey()).startsWith("cxs_live_");
		assertThat(response.keyPrefix()).isEqualTo(response.plainKey().substring(0, 16));
		assertThat(response.status()).isEqualTo("ACTIVE");

		ArgumentCaptor<String> hashCaptor = ArgumentCaptor.forClass(String.class);
		verify(apiKeyRepository).insertApiKey(eq(businessId), eq(branchId), eq("CRM Sync"), anyString(),
				hashCaptor.capture(), eq(userId), eq(FIXED_NOW));
		assertThat(hashCaptor.getValue()).isEqualTo(ApiKeyService.sha256Hex(response.plainKey()));
		assertThat(hashCaptor.getValue()).isNotEqualTo(response.plainKey());
	}

	@Test
	void listKeys_neverExposesPlainKey() {
		UUID keyId = UUID.randomUUID();
		when(apiKeyRepository.findByBranch(businessId, branchId)).thenReturn(List.of(
				new ApiKeyRow(keyId, businessId, branchId, "ERP", "cxs_live_1234567", "secret_hash", "ACTIVE", null,
						userId, FIXED_NOW, null)));

		List<ApiKeyResponse> list = service.listKeys("jwt", businessId, branchId);
		assertThat(list).hasSize(1);
		assertThat(list.getFirst().keyPrefix()).isEqualTo("cxs_live_1234567");
	}

	@Test
	void authenticate_acceptsActiveKeyAndRejectsRevokedOrInvalid() {
		String rawKey = "cxs_live_valid_secret_key";
		String hash = ApiKeyService.sha256Hex(rawKey);
		UUID keyId = UUID.randomUUID();
		ApiKeyRow activeRow = new ApiKeyRow(keyId, businessId, branchId, "DW", "cxs_live_valid_s", hash, "ACTIVE", null,
				userId, FIXED_NOW, null);

		when(apiKeyRepository.findByHash(hash)).thenReturn(Optional.of(activeRow));
		assertThat(service.authenticate(rawKey)).isPresent();
		verify(apiKeyRepository).touchLastUsed(keyId, FIXED_NOW);

		ApiKeyRow revokedRow = new ApiKeyRow(keyId, businessId, branchId, "DW", "cxs_live_valid_s", hash, "REVOKED",
				null, userId, FIXED_NOW, FIXED_NOW);
		when(apiKeyRepository.findByHash(hash)).thenReturn(Optional.of(revokedRow));
		assertThat(service.authenticate(rawKey)).isEmpty();

		assertThat(service.authenticate("cxs_live_unknown")).isEmpty();
	}

	@Test
	void revokeAndRegenerate_updatesStatusAndCreatesNewKey() {
		UUID oldKeyId = UUID.randomUUID();
		UUID newKeyId = UUID.randomUUID();
		ApiKeyRow existing = new ApiKeyRow(oldKeyId, businessId, branchId, "CRM", "cxs_live_old", "old_hash", "ACTIVE",
				null, userId, FIXED_NOW, null);
		when(apiKeyRepository.findById(businessId, branchId, oldKeyId)).thenReturn(Optional.of(existing));
		when(apiKeyRepository.insertApiKey(eq(businessId), eq(branchId), eq("CRM"), anyString(), anyString(), eq(userId),
				eq(FIXED_NOW)))
				.thenAnswer(inv -> new ApiKeyRow(newKeyId, businessId, branchId, "CRM", inv.getArgument(3),
						inv.getArgument(4), "ACTIVE", null, userId, FIXED_NOW, null));

		ApiKeyResponse revoked = service.revokeKey("jwt", businessId, branchId, oldKeyId);
		assertThat(revoked.status()).isEqualTo("REVOKED");
		verify(apiKeyRepository).revokeApiKey(oldKeyId, FIXED_NOW);

		CreateApiKeyResponse regenerated = service.regenerateKey("jwt", userId, businessId, branchId, oldKeyId);
		assertThat(regenerated.id()).isEqualTo(newKeyId);
		assertThat(regenerated.plainKey()).startsWith("cxs_live_");
	}

	@Test
	void requireAccess_rejectsUnauthorizedBranch() {
		UUID otherBranch = UUID.randomUUID();
		assertThatThrownBy(() -> service.listKeys("jwt", businessId, otherBranch))
				.isInstanceOf(ApiException.class);
	}

	@Test
	void externalController_blocksCrossBranchAndLogsWithoutPlainKey() {
		String rawKey = "cxs_live_branch_a_key";
		String hash = ApiKeyService.sha256Hex(rawKey);
		UUID keyId = UUID.randomUUID();
		ApiKeyRow keyRow = new ApiKeyRow(keyId, businessId, branchId, "CRM", "cxs_live_branch_", hash, "ACTIVE", null,
				userId, FIXED_NOW, null);
		when(apiKeyRepository.findByHash(hash)).thenReturn(Optional.of(keyRow));

		MockHttpServletRequest req = new MockHttpServletRequest("GET", "/api/v1/external/reviews");
		req.setRemoteAddr("203.0.113.10");

		UUID otherBranchId = UUID.randomUUID();
		var forbidden = externalController.exportReviews(rawKey, otherBranchId, 0, 50, req);
		assertThat(forbidden.getStatusCode().value()).isEqualTo(403);
		verify(apiKeyRepository).insertRequestLog(eq(keyId), eq(businessId), eq(branchId), eq("GET"),
				eq("/api/v1/external/reviews"), eq(403), eq(false), eq("203.0.113.10"), anyString(), eq(FIXED_NOW));

		when(apiKeyRepository.findReviewsByBranch(businessId, branchId, 51, 0)).thenReturn(List.of(
				new FeedbackExportRow(UUID.randomUUID(), businessId, branchId, UUID.randomUUID(), "Dịch vụ tốt",
						"SUPPORT", false, 1, "NEW", FIXED_NOW)));
		var ok = externalController.exportReviews(rawKey, null, 0, 50, req);
		assertThat(ok.getStatusCode().value()).isEqualTo(200);
		@SuppressWarnings("unchecked")
		PagedResponse<ExternalReviewDto> body = (PagedResponse<ExternalReviewDto>) ok.getBody();
		assertThat(body.items()).hasSize(1);
		assertThat(body.items().getFirst().commentText()).isEqualTo("Dịch vụ tốt");

		when(apiKeyRepository.findCustomersByBranch(businessId, branchId, 51, 0)).thenReturn(List.of(
				new CustomerExportRow(UUID.randomUUID(), businessId, branchId, UUID.randomUUID(), "Nguyễn Văn A",
						"0901234567", "PROMOTERS", 5, 0, FIXED_NOW)));
		var okCustomers = externalController.exportCustomers(rawKey, branchId, 0, 50, req);
		assertThat(okCustomers.getStatusCode().value()).isEqualTo(200);
		@SuppressWarnings("unchecked")
		PagedResponse<ExternalCustomerDto> customerBody = (PagedResponse<ExternalCustomerDto>) okCustomers.getBody();
		assertThat(customerBody.items()).hasSize(1);
		assertThat(customerBody.items().getFirst().customerName()).isEqualTo("Nguyễn Văn A");
	}

}
