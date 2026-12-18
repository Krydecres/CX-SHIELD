package com.cxshield.backend.funnel;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.URI;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import com.cxshield.backend.account.AccountRepository;
import com.cxshield.backend.audit.AuditLogService;
import com.cxshield.backend.funnel.ReviewPlatformRepository.PlatformDistributionRow;
import com.cxshield.backend.funnel.ReviewPlatformRepository.ReviewPlatformRow;
import com.cxshield.backend.funnel.dto.ReviewPlatformDtos.PlatformDistributionItem;
import com.cxshield.backend.funnel.dto.ReviewPlatformDtos.PlatformDistributionResponse;
import com.cxshield.backend.funnel.dto.ReviewPlatformDtos.PlatformWeightItem;
import com.cxshield.backend.funnel.dto.ReviewPlatformDtos.ReviewPlatformItemDto;
import com.cxshield.backend.funnel.dto.ReviewPlatformDtos.ReviewPlatformsResponse;
import com.cxshield.backend.funnel.dto.ReviewPlatformDtos.SaveReviewPlatformsRequest;
import com.cxshield.backend.funnel.dto.ReviewPlatformDtos.UpdatePlatformWeightsRequest;

/**
 * E21.1 (SCRUM-278): Quản lý cấu hình đa kênh đánh giá và tỷ lệ điều hướng theo chi nhánh.
 */
@Service
public class ReviewPlatformService {

	public static final Set<String> SUPPORTED_PLATFORMS = Set.of(
			"Google Maps",
			"GOOGLE",
			"TripAdvisor",
			"Fanpage",
			"Bing Maps",
			"Apple Maps");

	private static final BigDecimal HUNDRED = new BigDecimal("100.00");

	private final AccountRepository accountRepository;
	private final ReviewPlatformRepository platforms;
	private final AuditLogService auditLogService;

	public ReviewPlatformService(AccountRepository accountRepository, ReviewPlatformRepository platforms) {
		this(accountRepository, platforms, null);
	}

	@Autowired
	public ReviewPlatformService(AccountRepository accountRepository, ReviewPlatformRepository platforms,
			@Autowired(required = false) AuditLogService auditLogService) {
		this.accountRepository = accountRepository;
		this.platforms = platforms;
		this.auditLogService = auditLogService;
	}

	public ReviewPlatformsResponse getPlatforms(String token, UUID branchId) {
		accountRepository.findBranch(token, branchId)
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy chi nhánh."));
		List<ReviewPlatformItemDto> items = platforms.findAllByBranchId(token, branchId).stream()
				.map(this::toDto)
				.toList();
		return new ReviewPlatformsResponse(branchId, items);
	}

	public ReviewPlatformsResponse savePlatforms(String token, UUID branchId, SaveReviewPlatformsRequest request) {
		return savePlatforms(token, null, branchId, request);
	}

	public ReviewPlatformsResponse savePlatforms(String token, UUID actorUserId, UUID branchId,
			SaveReviewPlatformsRequest request) {
		var branch = accountRepository.findBranch(token, branchId)
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy chi nhánh."));

		validatePlatforms(request.platforms());

		List<ReviewPlatformRow> existing = platforms.findAllByBranchId(token, branchId);
		Map<String, ReviewPlatformRow> byName = new HashMap<>();
		for (ReviewPlatformRow row : existing) {
			if (row.platformName() != null) {
				byName.put(row.platformName().toLowerCase(), row);
				if (isGoogle(row.platformName())) {
					byName.putIfAbsent("google", row);
					byName.putIfAbsent("google maps", row);
				}
			}
		}

		Set<UUID> touchedIds = new HashSet<>();
		List<ReviewPlatformItemDto> saved = new ArrayList<>();
		for (ReviewPlatformItemDto item : request.platforms()) {
			String normalizedName = normalizePlatformName(item.platformName());
			String directUrl = item.reviewDirectUrl() != null ? item.reviewDirectUrl().trim() : null;
			if ((directUrl == null || directUrl.isBlank()) && isGoogle(normalizedName)
					&& item.googlePlaceId() != null && !item.googlePlaceId().isBlank()) {
				directUrl = "https://search.google.com/local/writereview?placeid=" + item.googlePlaceId().trim();
			}

			ReviewPlatformRow existingRow = item.id() != null
					? existing.stream().filter(r -> r.id().equals(item.id())).findFirst().orElse(null)
					: byName.get(normalizedName.toLowerCase());
			if (existingRow == null && isGoogle(normalizedName)) {
				existingRow = byName.get("google");
			}

			// SCRUM-623: giữ nguyên platform_name = 'GOOGLE' để GoogleMetricsSnapshotJob không mất dữ liệu chi nhánh.
			String persistedName = (existingRow != null && isGoogle(existingRow.platformName()) && isGoogle(normalizedName))
					? existingRow.platformName()
					: normalizedName;

			Map<String, Object> values = new HashMap<>();
			values.put("platform_name", persistedName);
			values.put("google_place_id", item.googlePlaceId());
			values.put("review_direct_url", directUrl);
			values.put("place_name", item.placeName() != null ? item.placeName() : branch.name());
			values.put("place_address", item.placeAddress());
			values.put("connection_status", item.isActive() ? "CONNECTED" : "DISCONNECTED");
			values.put("routing_weight_percent", item.routingWeightPercent());
			values.put("is_active", item.isActive());

			ReviewPlatformRow resultRow;
			if (existingRow != null) {
				resultRow = platforms.update(token, existingRow.id(), values)
						.orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN,
								"Chỉ Chủ cơ sở hoặc Quản lý chi nhánh được lưu cấu hình kênh đánh giá."));
			} else {
				values.put("business_id", branch.businessId());
				values.put("branch_id", branchId);
				resultRow = platforms.insert(token, values)
						.orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN,
								"Chỉ Chủ cơ sở hoặc Quản lý chi nhánh được lưu cấu hình kênh đánh giá."));
			}
			touchedIds.add(resultRow.id());
			saved.add(toDto(resultRow));
		}

		// SCRUM-628: kênh hiện có nhưng không nằm trong yêu cầu mới phải tắt để tổng tỷ lệ active trong DB không vượt 100%.
		for (ReviewPlatformRow row : existing) {
			if (touchedIds.contains(row.id())) {
				continue;
			}
			boolean currentlyActive = Boolean.TRUE.equals(row.isActive());
			boolean positiveWeight = row.routingWeightPercent() != null
					&& row.routingWeightPercent().compareTo(BigDecimal.ZERO) > 0;
			if (currentlyActive || positiveWeight) {
				Map<String, Object> deactivateValues = new LinkedHashMap<>();
				deactivateValues.put("is_active", false);
				deactivateValues.put("connection_status", "DISCONNECTED");
				deactivateValues.put("routing_weight_percent", BigDecimal.ZERO);
				platforms.update(token, row.id(), deactivateValues)
						.orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN,
								"Chỉ Chủ cơ sở hoặc Quản lý chi nhánh được lưu cấu hình kênh đánh giá."));
			}
		}

		if (auditLogService != null && actorUserId != null) {
			List<Map<String, Object>> beforeList = existing.stream()
					.map(r -> Map.<String, Object>of(
							"platform", r.platformName() != null ? r.platformName() : "",
							"active", Boolean.TRUE.equals(r.isActive()),
							"weight", r.routingWeightPercent() != null ? r.routingWeightPercent() : BigDecimal.ZERO))
					.toList();
			List<Map<String, Object>> afterList = saved.stream()
					.map(s -> Map.<String, Object>of(
							"platform", s.platformName() != null ? s.platformName() : "",
							"active", s.isActive(),
							"weight", s.routingWeightPercent() != null ? s.routingWeightPercent() : BigDecimal.ZERO))
					.toList();
			auditLogService.recordForUser(token, branch.businessId(), actorUserId, "UPDATE", "REVIEW_PLATFORMS",
					branchId.toString(), branchId,
					Map.of("platforms", beforeList),
					Map.of("platforms", afterList),
					"Cập nhật cấu hình kênh đánh giá đa nền tảng");
		}

		return new ReviewPlatformsResponse(branchId, saved);
	}

	/**
	 * SCRUM-302 (E21.2): cập nhật nhanh tỷ lệ % phân luồng và trạng thái bật/tắt của các kênh đã cấu hình
	 * mà không cần gửi lại toàn bộ URL/Place ID. Tổng tỷ lệ của các kênh đang bật phải đúng 100%.
	 */
	public ReviewPlatformsResponse updateWeights(String token, UUID actorUserId, UUID branchId,
			UpdatePlatformWeightsRequest request) {
		var branch = accountRepository.findBranch(token, branchId)
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy chi nhánh."));
		if (request == null || request.weights() == null || request.weights().isEmpty()) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Danh sách tỷ lệ không được để trống.");
		}

		List<ReviewPlatformRow> existing = platforms.findAllByBranchId(token, branchId);
		Map<UUID, ReviewPlatformRow> byId = new HashMap<>();
		Map<String, ReviewPlatformRow> byName = new HashMap<>();
		for (ReviewPlatformRow row : existing) {
			byId.put(row.id(), row);
			if (row.platformName() != null) {
				byName.put(row.platformName().toLowerCase(), row);
				if (isGoogle(row.platformName())) {
					byName.putIfAbsent("google", row);
					byName.putIfAbsent("google maps", row);
				}
			}
		}

		Set<UUID> seenIds = new HashSet<>();
		BigDecimal activeSum = BigDecimal.ZERO;
		int activeCount = 0;
		List<Map.Entry<ReviewPlatformRow, PlatformWeightItem>> resolved = new ArrayList<>();

		for (PlatformWeightItem item : request.weights()) {
			ReviewPlatformRow target = item.id() != null ? byId.get(item.id()) : null;
			if (target == null && item.platformName() != null && !item.platformName().isBlank()) {
				target = byName.get(item.platformName().trim().toLowerCase());
			}
			if (target == null) {
				throw new ResponseStatusException(HttpStatus.NOT_FOUND,
						"Không tìm thấy kênh đánh giá cần cập nhật tỷ lệ.");
			}
			if (!seenIds.add(target.id())) {
				throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
						"Trùng lặp kênh trong danh sách cập nhật tỷ lệ: " + target.platformName());
			}
			BigDecimal weight = item.routingWeightPercent();
			if (weight == null || weight.compareTo(BigDecimal.ZERO) < 0 || weight.compareTo(HUNDRED) > 0) {
				throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
						"Tỷ lệ điều hướng phải nằm trong khoảng 0 - 100%.");
			}
			if (item.isActive()) {
				boolean hasUrl = target.reviewDirectUrl() != null && isValidHttpUrl(target.reviewDirectUrl().trim());
				boolean hasGooglePlace = isGoogle(target.platformName()) && target.googlePlaceId() != null
						&& !target.googlePlaceId().isBlank();
				if (!hasUrl && !hasGooglePlace) {
					throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
							"Kênh đang bật (" + target.platformName() + ") chưa có đường dẫn đánh giá hợp lệ.");
				}
				activeCount++;
				activeSum = activeSum.add(weight);
			}
			resolved.add(Map.entry(target, item));
		}

		// Cộng thêm trọng số các kênh đang bật nhưng không có trong request để bảo đảm tổng toàn chi nhánh = 100%.
		for (ReviewPlatformRow row : existing) {
			if (!seenIds.contains(row.id()) && Boolean.TRUE.equals(row.isActive())) {
				activeCount++;
				activeSum = activeSum.add(row.routingWeightPercent() != null ? row.routingWeightPercent() : BigDecimal.ZERO);
			}
		}

		if (activeCount > 0 && activeSum.compareTo(HUNDRED) != 0) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
					"Tổng tỷ lệ điều hướng của các kênh đang bật phải bằng 100% (hiện tại: "
							+ activeSum.stripTrailingZeros().toPlainString() + "%).");
		}

		List<ReviewPlatformItemDto> updated = new ArrayList<>();
		for (var entry : resolved) {
			ReviewPlatformRow row = entry.getKey();
			PlatformWeightItem item = entry.getValue();
			Map<String, Object> values = new LinkedHashMap<>();
			values.put("is_active", item.isActive());
			values.put("connection_status", item.isActive() ? "CONNECTED" : "DISCONNECTED");
			values.put("routing_weight_percent", item.isActive() ? item.routingWeightPercent() : BigDecimal.ZERO);
			ReviewPlatformRow savedRow = platforms.update(token, row.id(), values)
					.orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN,
							"Chỉ Chủ cơ sở hoặc Quản lý chi nhánh được cập nhật tỷ lệ phân luồng."));
			updated.add(toDto(savedRow));
		}

		if (auditLogService != null && actorUserId != null) {
			auditLogService.recordForUser(token, branch.businessId(), actorUserId, "UPDATE", "REVIEW_PLATFORMS",
					branchId.toString(), branchId,
					Map.of("action", "update_weights"),
					Map.of("updatedCount", updated.size()),
					"Cập nhật tỷ lệ phân luồng đánh giá đa nền tảng");
		}

		return getPlatforms(token, branchId);
	}

	/**
	 * SCRUM-302 (E21.2): trả về thống kê phân bổ thực tế so với tỷ lệ % đã cấu hình trên từng nền tảng.
	 */
	public PlatformDistributionResponse getDistribution(String token, UUID branchId) {
		accountRepository.findBranch(token, branchId)
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy chi nhánh."));
		List<PlatformDistributionRow> rows = platforms.findDistributionByBranch(token, branchId);
		long totalAssigned = rows.stream().mapToLong(PlatformDistributionRow::assignedCount).sum();
		long totalClicks = rows.stream().mapToLong(PlatformDistributionRow::redirectClickedCount).sum();

		List<PlatformDistributionItem> items = rows.stream().map(row -> {
			BigDecimal actualShare = totalAssigned > 0
					? BigDecimal.valueOf(row.assignedCount())
							.multiply(HUNDRED)
							.divide(BigDecimal.valueOf(totalAssigned), 2, RoundingMode.HALF_UP)
					: BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
			String displayName = isGoogle(row.platformName()) ? "Google Maps" : row.platformName();
			return new PlatformDistributionItem(
					row.platformId(),
					displayName,
					Boolean.TRUE.equals(row.isActive()),
					row.routingWeightPercent() != null ? row.routingWeightPercent() : BigDecimal.ZERO,
					row.assignedCount(),
					row.redirectClickedCount(),
					actualShare);
		}).toList();

		return new PlatformDistributionResponse(branchId, totalAssigned, totalClicks, items);
	}

	void validatePlatforms(List<ReviewPlatformItemDto> items) {
		if (items == null) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Danh sách kênh đánh giá không được để trống.");
		}
		Set<String> seenNames = new HashSet<>();
		BigDecimal activeWeightSum = BigDecimal.ZERO;
		int activeCount = 0;

		for (ReviewPlatformItemDto item : items) {
			if (item.platformName() == null || item.platformName().isBlank()) {
				throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Tên nền tảng không được để trống.");
			}
			String normalized = normalizePlatformName(item.platformName());
			if (!isSupportedPlatform(normalized)) {
				throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
						"Nền tảng không được hỗ trợ: " + item.platformName());
			}
			if (!seenNames.add(normalized.toLowerCase())) {
				throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
						"Trùng lặp kênh đánh giá: " + normalized);
			}
			BigDecimal weight = item.routingWeightPercent();
			if (weight == null || weight.compareTo(BigDecimal.ZERO) < 0 || weight.compareTo(HUNDRED) > 0) {
				throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
						"Tỷ lệ điều hướng phải nằm trong khoảng 0 - 100%.");
			}
			if (item.isActive()) {
				activeCount++;
				activeWeightSum = activeWeightSum.add(weight);
				boolean hasUrl = item.reviewDirectUrl() != null && isValidHttpUrl(item.reviewDirectUrl().trim());
				boolean hasGooglePlace = isGoogle(normalized) && item.googlePlaceId() != null
						&& !item.googlePlaceId().isBlank();
				if (!hasUrl && !hasGooglePlace) {
					throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
							"Kênh đang bật (" + normalized + ") phải có đường dẫn đánh giá hợp lệ (http/https).");
				}
			}
		}

		if (activeCount > 0 && activeWeightSum.compareTo(HUNDRED) != 0) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
					"Tổng tỷ lệ điều hướng của các kênh đang bật phải bằng 100% (hiện tại: "
							+ activeWeightSum.stripTrailingZeros().toPlainString() + "%).");
		}
	}

	private boolean isSupportedPlatform(String name) {
		return SUPPORTED_PLATFORMS.stream().anyMatch(p -> p.equalsIgnoreCase(name));
	}

	private String normalizePlatformName(String name) {
		String trimmed = name.trim();
		for (String supported : SUPPORTED_PLATFORMS) {
			if (supported.equalsIgnoreCase(trimmed)) {
				return supported;
			}
		}
		return trimmed;
	}

	private boolean isGoogle(String name) {
		return "GOOGLE".equalsIgnoreCase(name) || "Google Maps".equalsIgnoreCase(name);
	}

	private boolean isValidHttpUrl(String url) {
		if (url == null || url.isBlank()) {
			return false;
		}
		try {
			URI uri = URI.create(url.trim());
			String scheme = uri.getScheme();
			String host = uri.getHost();
			return scheme != null
					&& ("https".equalsIgnoreCase(scheme) || "http".equalsIgnoreCase(scheme))
					&& host != null && !host.isBlank();
		}
		catch (IllegalArgumentException ex) {
			return false;
		}
	}

	private ReviewPlatformItemDto toDto(ReviewPlatformRow row) {
		return new ReviewPlatformItemDto(
				row.id(),
				row.platformName(),
				row.googlePlaceId(),
				row.reviewDirectUrl(),
				row.placeName(),
				row.placeAddress(),
				row.connectionStatus(),
				row.routingWeightPercent() != null ? row.routingWeightPercent() : HUNDRED,
				Boolean.TRUE.equals(row.isActive()));
	}

}
