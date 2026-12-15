package com.cxshield.backend.brand;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import com.cxshield.backend.account.AccountRepository;
import com.cxshield.backend.account.AccountRepository.MembershipRow;
import com.cxshield.backend.brand.BrandSettingsRepository.BrandSettingsRow;
import com.cxshield.backend.brand.dto.BrandDtos.BrandSettingsResponse;
import com.cxshield.backend.brand.dto.BrandDtos.UpdateBrandSettingsRequest;
import com.cxshield.backend.common.ApiException;
import com.cxshield.backend.config.CxShieldProperties;
import com.cxshield.backend.files.StoredFileRepository;

/**
 * Nghiệp vụ cấu hình thương hiệu trang khảo sát (SCRUM-276 / D3-06).
 */
@Service
public class BrandSettingsService {

	public static final String DEFAULT_PRIMARY_COLOR = "#1E40AF";
	public static final String DEFAULT_THANK_YOU_MESSAGE = "Cảm ơn bạn đã góp ý!";
	private static final Set<String> ALLOWED_ROLES = Set.of("OWNER", "BRANCH_MANAGER");

	private final AccountRepository accountRepository;
	private final BrandSettingsRepository brandSettingsRepository;
	private final CxShieldProperties properties;

	/** File tải lên qua backend (JDBC); null ở test cũ. */
	private final StoredFileRepository storedFiles;

	public BrandSettingsService(AccountRepository accountRepository, BrandSettingsRepository brandSettingsRepository,
			CxShieldProperties properties) {
		this(accountRepository, brandSettingsRepository, properties, null);
	}

	@Autowired
	public BrandSettingsService(AccountRepository accountRepository, BrandSettingsRepository brandSettingsRepository,
			CxShieldProperties properties, @Autowired(required = false) StoredFileRepository storedFiles) {
		this.accountRepository = accountRepository;
		this.brandSettingsRepository = brandSettingsRepository;
		this.properties = properties;
		this.storedFiles = storedFiles;
	}

	public BrandSettingsResponse getBrandSettings(String token, UUID userId, UUID businessId) {
		MembershipRow membership = requireMembership(token, userId, businessId);
		Optional<BrandSettingsRow> settings = brandSettingsRepository.findByBusinessId(businessId);
		if (settings.isPresent()) {
			BrandSettingsRow row = settings.get();
			return new BrandSettingsResponse(
					businessId,
					row.logoUrl(),
					row.primaryColor() != null ? row.primaryColor() : DEFAULT_PRIMARY_COLOR,
					row.thankYouMessage());
		}

		String fallbackLogo = membership.businesses() != null ? membership.businesses().logoUrl() : null;
		String fallbackColor = membership.businesses() != null && membership.businesses().primaryColor() != null
				? membership.businesses().primaryColor()
				: DEFAULT_PRIMARY_COLOR;
		return new BrandSettingsResponse(businessId, fallbackLogo, fallbackColor, null);
	}

	public BrandSettingsResponse updateBrandSettings(String token, UUID userId, UUID businessId,
			UpdateBrandSettingsRequest request) {
		MembershipRow membership = requireMembership(token, userId, businessId);
		String roleName = membership.roleName() != null ? membership.roleName().trim().toUpperCase(Locale.ROOT) : "";
		if (!ALLOWED_ROLES.contains(roleName)) {
			throw ApiException.forbidden("Chỉ Chủ cơ sở hoặc Quản lý mới được cấu hình thương hiệu.");
		}

		String logoUrl = blankToNull(request.logoUrl());
		boolean legacyStorageUrl = logoUrl != null && logoUrl.startsWith(properties.supabase().publicLogoPrefix());
		boolean storedFile = storedFiles != null && storedFiles.isStoredFileUrl(logoUrl);
		if (logoUrl != null && !legacyStorageUrl && !storedFile) {
			throw ApiException.badRequest("INVALID_LOGO_URL", "Logo phải được tải lên qua hệ thống.");
		}

		String primaryColor = request.primaryColor().trim().toUpperCase();
		String thankYouMessage = blankToNull(request.thankYouMessage());

		BrandSettingsRow saved = brandSettingsRepository.upsert(businessId, logoUrl, primaryColor, thankYouMessage);

		Map<String, Object> businessUpdate = new LinkedHashMap<>();
		businessUpdate.put("logo_url", logoUrl);
		businessUpdate.put("primary_color", primaryColor);
		accountRepository.updateBusinessProfile(token, businessId, businessUpdate);

		return new BrandSettingsResponse(businessId, saved.logoUrl(), saved.primaryColor(), saved.thankYouMessage());
	}

	public Optional<BrandSettingsRow> findPublicBrandSettings(UUID businessId) {
		return brandSettingsRepository.findByBusinessId(businessId);
	}

	private MembershipRow requireMembership(String token, UUID userId, UUID businessId) {
		return accountRepository.findActiveMemberships(token, userId)
			.stream()
			.filter(m -> businessId.equals(m.businessId()))
			.findFirst()
			.orElseThrow(() -> ApiException.notFound("BUSINESS_NOT_FOUND", "Không tìm thấy cơ sở."));
	}

	private String blankToNull(String value) {
		return value == null || value.isBlank() ? null : value.trim();
	}

}
