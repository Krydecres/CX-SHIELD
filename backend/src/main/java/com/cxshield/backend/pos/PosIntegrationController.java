package com.cxshield.backend.pos;

import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.cxshield.backend.pos.dto.PosDtos.PosConnectionTestResponse;
import com.cxshield.backend.pos.dto.PosDtos.PosIntegrationRequest;
import com.cxshield.backend.pos.dto.PosDtos.PosIntegrationResponse;
import com.cxshield.backend.pos.dto.PosDtos.PosIntegrationWithTokenResponse;
import com.cxshield.backend.pos.dto.PosDtos.PosProviderResponse;
import com.cxshield.backend.pos.dto.PosDtos.PosSyncResponse;
import com.cxshield.backend.pos.dto.PosDtos.PosTransactionResponse;

import jakarta.validation.Valid;

/** API màn D5-08 Kết nối POS theo chi nhánh (E10.1 · SCRUM-284). */
@RestController
@RequestMapping("/api/v1")
public class PosIntegrationController {

	private static final String BASE = "/businesses/{businessId}/branches/{branchId}/pos-integrations";

	private final PosIntegrationService service;

	public PosIntegrationController(PosIntegrationService service) {
		this.service = service;
	}

	@GetMapping("/pos/providers")
	public List<PosProviderResponse> providers() {
		return service.providers();
	}

	@GetMapping(BASE)
	public List<PosIntegrationResponse> list(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID businessId,
			@PathVariable UUID branchId) {
		return service.list(jwt.getTokenValue(), userId(jwt), businessId, branchId);
	}

	@PostMapping(BASE)
	@ResponseStatus(HttpStatus.CREATED)
	public PosIntegrationWithTokenResponse create(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID businessId,
			@PathVariable UUID branchId, @Valid @RequestBody PosIntegrationRequest request) {
		return service.create(jwt.getTokenValue(), userId(jwt), businessId, branchId, request);
	}

	@PutMapping(BASE + "/{integrationId}")
	public PosIntegrationResponse update(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID businessId,
			@PathVariable UUID branchId, @PathVariable UUID integrationId,
			@Valid @RequestBody PosIntegrationRequest request) {
		return service.update(jwt.getTokenValue(), userId(jwt), businessId, branchId, integrationId, request);
	}

	@DeleteMapping(BASE + "/{integrationId}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	public void delete(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID businessId, @PathVariable UUID branchId,
			@PathVariable UUID integrationId) {
		service.delete(jwt.getTokenValue(), userId(jwt), businessId, branchId, integrationId);
	}

	@PostMapping(BASE + "/{integrationId}/regenerate-token")
	public PosIntegrationWithTokenResponse regenerateToken(@AuthenticationPrincipal Jwt jwt,
			@PathVariable UUID businessId, @PathVariable UUID branchId, @PathVariable UUID integrationId) {
		return service.regenerateToken(jwt.getTokenValue(), userId(jwt), businessId, branchId, integrationId);
	}

	@PostMapping(BASE + "/{integrationId}/test-connection")
	public PosConnectionTestResponse testConnection(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID businessId,
			@PathVariable UUID branchId, @PathVariable UUID integrationId) {
		return service.testConnection(jwt.getTokenValue(), userId(jwt), businessId, branchId, integrationId);
	}

	@PostMapping(BASE + "/{integrationId}/sync")
	public PosSyncResponse sync(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID businessId,
			@PathVariable UUID branchId, @PathVariable UUID integrationId) {
		return service.syncNow(jwt.getTokenValue(), userId(jwt), businessId, branchId, integrationId);
	}

	@PostMapping(BASE + "/{integrationId}/register-webhook")
	public PosIntegrationWithTokenResponse registerWebhook(@AuthenticationPrincipal Jwt jwt,
			@PathVariable UUID businessId, @PathVariable UUID branchId, @PathVariable UUID integrationId) {
		return service.registerWebhook(jwt.getTokenValue(), userId(jwt), businessId, branchId, integrationId);
	}

	@PostMapping(BASE + "/{integrationId}/test-invoice")
	@ResponseStatus(HttpStatus.CREATED)
	public PosTransactionResponse testInvoice(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID businessId,
			@PathVariable UUID branchId, @PathVariable UUID integrationId) {
		return service.createTestInvoice(jwt.getTokenValue(), userId(jwt), businessId, branchId, integrationId);
	}

	@GetMapping(BASE + "/{integrationId}/transactions")
	public List<PosTransactionResponse> transactions(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID businessId,
			@PathVariable UUID branchId, @PathVariable UUID integrationId,
			@RequestParam(defaultValue = "50") int limit) {
		return service.listTransactions(jwt.getTokenValue(), userId(jwt), businessId, branchId, integrationId, limit);
	}

	private static UUID userId(Jwt jwt) {
		return UUID.fromString(jwt.getSubject());
	}

}
