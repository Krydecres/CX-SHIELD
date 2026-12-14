package com.cxshield.backend.apikey;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import com.cxshield.backend.account.AccountRepository;
import com.cxshield.backend.account.AccountRepository.BranchRow;
import com.cxshield.backend.apikey.ApiKeyRepository.ApiKeyRow;
import com.cxshield.backend.apikey.ApiKeyRepository.ApiRequestLogRow;
import com.cxshield.backend.apikey.dto.ApiKeyDtos.ApiKeyResponse;
import com.cxshield.backend.apikey.dto.ApiKeyDtos.ApiRequestLogResponse;
import com.cxshield.backend.apikey.dto.ApiKeyDtos.CreateApiKeyRequest;
import com.cxshield.backend.apikey.dto.ApiKeyDtos.CreateApiKeyResponse;
import com.cxshield.backend.apikey.dto.ApiKeyDtos.ExternalCustomerDto;
import com.cxshield.backend.apikey.dto.ApiKeyDtos.ExternalReviewDto;
import com.cxshield.backend.apikey.dto.ApiKeyDtos.PagedResponse;
import com.cxshield.backend.common.ApiException;

@Service
public class ApiKeyService {

	private static final String KEY_PREFIX = "cxs_live_";
	private static final int RANDOM_BYTES = 32;
	private static final int DISPLAY_PREFIX_LENGTH = 16;
	private static final int MAX_PAGE_SIZE = 100;

	private final AccountRepository accountRepository;
	private final ApiKeyRepository apiKeyRepository;
	private final SecureRandom secureRandom;
	private final Clock clock;

	@Autowired
	public ApiKeyService(AccountRepository accountRepository, ApiKeyRepository apiKeyRepository) {
		this(accountRepository, apiKeyRepository, new SecureRandom(), Clock.systemUTC());
	}

	ApiKeyService(AccountRepository accountRepository, ApiKeyRepository apiKeyRepository, SecureRandom secureRandom,
			Clock clock) {
		this.accountRepository = accountRepository;
		this.apiKeyRepository = apiKeyRepository;
		this.secureRandom = secureRandom;
		this.clock = clock;
	}

	public List<ApiKeyResponse> listKeys(String token, UUID businessId, UUID branchId) {
		requireAccess(token, businessId, branchId);
		return apiKeyRepository.findByBranch(businessId, branchId).stream()
				.map(ApiKeyService::toResponse)
				.toList();
	}

	public CreateApiKeyResponse createKey(String token, UUID userId, UUID businessId, UUID branchId,
			CreateApiKeyRequest request) {
		requireAccess(token, businessId, branchId);
		return generateAndSaveKey(userId, businessId, branchId, request.name().trim());
	}

	public ApiKeyResponse revokeKey(String token, UUID businessId, UUID branchId, UUID keyId) {
		requireAccess(token, businessId, branchId);
		ApiKeyRow existing = apiKeyRepository.findById(businessId, branchId, keyId)
				.orElseThrow(() -> ApiException.notFound("API_KEY_NOT_FOUND", "Không tìm thấy API Key."));
		if ("REVOKED".equals(existing.status())) {
			return toResponse(existing);
		}
		Instant now = clock.instant();
		apiKeyRepository.revokeApiKey(existing.id(), now);
		return new ApiKeyResponse(existing.id(), existing.businessId(), existing.branchId(), existing.name(),
				existing.keyPrefix(), "REVOKED", existing.lastUsedAt(), existing.createdAt(), now);
	}

	public CreateApiKeyResponse regenerateKey(String token, UUID userId, UUID businessId, UUID branchId, UUID keyId) {
		requireAccess(token, businessId, branchId);
		ApiKeyRow existing = apiKeyRepository.findById(businessId, branchId, keyId)
				.orElseThrow(() -> ApiException.notFound("API_KEY_NOT_FOUND", "Không tìm thấy API Key."));
		if (!"REVOKED".equals(existing.status())) {
			apiKeyRepository.revokeApiKey(existing.id(), clock.instant());
		}
		return generateAndSaveKey(userId, businessId, branchId, existing.name());
	}

	public List<ApiRequestLogResponse> listLogs(String token, UUID businessId, UUID branchId, int limit) {
		requireAccess(token, businessId, branchId);
		int safeLimit = Math.max(1, Math.min(limit, 100));
		return apiKeyRepository.findRequestLogs(businessId, branchId, safeLimit).stream()
				.map(ApiKeyService::toLogResponse)
				.toList();
	}

	public Optional<ApiKeyRow> authenticate(String rawKey) {
		if (rawKey == null || rawKey.isBlank()) {
			return Optional.empty();
		}
		String keyHash = sha256Hex(rawKey.trim());
		Optional<ApiKeyRow> found = apiKeyRepository.findByHash(keyHash);
		if (found.isEmpty()) {
			return Optional.empty();
		}
		ApiKeyRow key = found.get();
		if (!"ACTIVE".equals(key.status())) {
			return Optional.empty();
		}
		apiKeyRepository.touchLastUsed(key.id(), clock.instant());
		return Optional.of(key);
	}

	public void logRequest(UUID apiKeyId, UUID businessId, UUID branchId, String method, String endpoint,
			int httpStatus, boolean isSuccess, String ipAddress, String errorMessage) {
		try {
			apiKeyRepository.insertRequestLog(apiKeyId, businessId, branchId, method, endpoint, httpStatus, isSuccess,
					ipAddress, errorMessage, clock.instant());
		} catch (RuntimeException ignored) {
			// Lỗi ghi log không được làm hỏng response chính của API tích hợp.
		}
	}

	public PagedResponse<ExternalReviewDto> exportReviews(UUID businessId, UUID branchId, int page, int size) {
		int safePage = Math.max(0, page);
		int safeSize = Math.max(1, Math.min(size, MAX_PAGE_SIZE));
		int offset = safePage * safeSize;
		List<ApiKeyRepository.FeedbackExportRow> rows = apiKeyRepository.findReviewsByBranch(businessId, branchId,
				safeSize + 1, offset);
		boolean hasMore = rows.size() > safeSize;
		List<ExternalReviewDto> items = rows.stream()
				.limit(safeSize)
				.map(row -> new ExternalReviewDto(
						row.id(),
						row.businessId(),
						row.branchId(),
						row.responseId(),
						row.commentText(),
						row.contactPurpose(),
						Boolean.TRUE.equals(row.isUrgentCallback()),
						row.urgencyLevel() != null ? row.urgencyLevel() : 1,
						row.status(),
						row.submittedAt()))
				.toList();
		return new PagedResponse<>(items, safePage, safeSize, hasMore);
	}

	public PagedResponse<ExternalCustomerDto> exportCustomers(UUID businessId, UUID branchId, int page, int size) {
		int safePage = Math.max(0, page);
		int safeSize = Math.max(1, Math.min(size, MAX_PAGE_SIZE));
		int offset = safePage * safeSize;
		List<ApiKeyRepository.CustomerExportRow> rows = apiKeyRepository.findCustomersByBranch(businessId, branchId,
				safeSize + 1, offset);
		boolean hasMore = rows.size() > safeSize;
		List<ExternalCustomerDto> items = rows.stream()
				.limit(safeSize)
				.map(row -> new ExternalCustomerDto(
						row.id(),
						row.businessId(),
						row.branchId(),
						row.customerId(),
						row.customerName(),
						row.customerPhone(),
						row.segment(),
						row.lastRating(),
						row.complaintCount() != null ? row.complaintCount() : 0,
						row.lastInteractionAt()))
				.toList();
		return new PagedResponse<>(items, safePage, safeSize, hasMore);
	}

	private CreateApiKeyResponse generateAndSaveKey(UUID userId, UUID businessId, UUID branchId, String name) {
		byte[] bytes = new byte[RANDOM_BYTES];
		secureRandom.nextBytes(bytes);
		String plainKey = KEY_PREFIX + Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
		String keyPrefix = plainKey.substring(0, Math.min(DISPLAY_PREFIX_LENGTH, plainKey.length()));
		String keyHash = sha256Hex(plainKey);
		Instant now = clock.instant();
		ApiKeyRow inserted = apiKeyRepository.insertApiKey(businessId, branchId, name, keyPrefix, keyHash, userId, now);
		return new CreateApiKeyResponse(
				inserted.id(),
				inserted.businessId(),
				inserted.branchId(),
				inserted.name(),
				inserted.keyPrefix(),
				plainKey,
				inserted.status(),
				inserted.createdAt());
	}

	private void requireAccess(String token, UUID businessId, UUID branchId) {
		List<BranchRow> branches = accountRepository.findBranches(token, businessId);
		if (branches.isEmpty()) {
			throw ApiException.notFound("BUSINESS_NOT_FOUND", "Không tìm thấy cơ sở hoặc bạn không có quyền truy cập.");
		}
		if (branches.stream().noneMatch(branch -> branch.id().equals(branchId))) {
			throw ApiException.notFound("BRANCH_NOT_FOUND", "Không tìm thấy chi nhánh hoặc bạn không có quyền truy cập.");
		}
	}

	static String sha256Hex(String value) {
		try {
			MessageDigest digest = MessageDigest.getInstance("SHA-256");
			byte[] hashed = digest.digest(value.getBytes(StandardCharsets.UTF_8));
			return HexFormat.of().formatHex(hashed);
		} catch (NoSuchAlgorithmException e) {
			throw new IllegalStateException("SHA-256 not available", e);
		}
	}

	private static ApiKeyResponse toResponse(ApiKeyRow row) {
		return new ApiKeyResponse(row.id(), row.businessId(), row.branchId(), row.name(), row.keyPrefix(),
				row.status(), row.lastUsedAt(), row.createdAt(), row.revokedAt());
	}

	private static ApiRequestLogResponse toLogResponse(ApiRequestLogRow row) {
		return new ApiRequestLogResponse(row.id(), row.apiKeyId(), row.businessId(), row.branchId(),
				row.httpMethod(), row.endpoint(), row.httpStatus(), row.isSuccess(), row.ipAddress(),
				row.errorMessage(), row.createdAt());
	}

}
