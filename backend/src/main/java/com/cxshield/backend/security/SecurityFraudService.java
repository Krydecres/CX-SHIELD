package com.cxshield.backend.security;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import com.cxshield.backend.account.AccountRepository;
import com.cxshield.backend.common.ApiException;
import com.cxshield.backend.security.SecurityFraudDtos.BlockIpRequest;
import com.cxshield.backend.security.SecurityFraudDtos.BlockedIpResponse;
import com.cxshield.backend.security.SecurityFraudDtos.RateLimitSettingsResponse;
import com.cxshield.backend.security.SecurityFraudDtos.UpdateRateLimitRequest;
import com.cxshield.backend.security.SecurityFraudRepository.BlockedIpRow;
import com.cxshield.backend.security.SecurityFraudRepository.RateLimitConfigRow;

/**
 * SCRUM-166 (E19.1): cấu hình rate-limit, quản lý IP bị chặn và hỗ trợ bộ lọc
 * {@link RateLimitIpBlockFilter}.
 *
 * <p>Nguyên tắc vận hành: <b>fail-open</b> — khi CSDL chưa cấu hình (Db tắt) hoặc
 * migration chưa chạy (bảng chưa tồn tại), filter bỏ qua kiểm tra thay vì chặn
 * nhầm toàn bộ lưu lượng. Cấu hình và danh sách chặn được cache 30 giây trong
 * bộ nhớ; bộ đếm sliding-window theo IP nằm trong tiến trình này.</p>
 */
@Service
public class SecurityFraudService {

	private static final Logger log = LoggerFactory.getLogger(SecurityFraudService.class);

	public static final String PUBLIC_PATTERN = "/api/v1/public/**";
	public static final String FEEDBACKS_PATTERN = "/api/v1/feedbacks/**";
	public static final int DEFAULT_PUBLIC_RPM = 60;
	public static final int DEFAULT_FEEDBACKS_RPM = 60;

	private static final long CACHE_SECONDS = 30;

	private final AccountRepository accountRepository;
	private final SecurityFraudRepository repository;
	private final Clock clock;

	private final Object cacheLock = new Object();
	private final AtomicBoolean warnedUnavailable = new AtomicBoolean(false);
	private final ConcurrentHashMap<String, Deque<Instant>> counters = new ConcurrentHashMap<>();

	private volatile List<RateLimitConfigRow> cachedConfigs = List.of();
	private volatile List<BlockedIpRow> cachedBlocks = List.of();
	private volatile Instant configsLoadedAt = Instant.EPOCH;
	private volatile Instant blocksLoadedAt = Instant.EPOCH;

	@Autowired
	public SecurityFraudService(AccountRepository accountRepository, SecurityFraudRepository repository) {
		this(accountRepository, repository, Clock.systemUTC());
	}

	SecurityFraudService(AccountRepository accountRepository, SecurityFraudRepository repository, Clock clock) {
		this.accountRepository = accountRepository;
		this.repository = repository;
		this.clock = clock;
	}

	/** Hạn mức hiệu lực cho một đường dẫn (+ cơ sở suy ra từ URL nếu có). */
	public record EffectiveRateLimit(String pathPattern, int requestsPerMinute, boolean enabled) {
	}

	public record RateLimitDecision(boolean allowed, long retryAfterSeconds) {
	}

	// ------------------------------------------------------------------
	// Quản trị (màn /fraud) — chỉ OWNER/ADMIN của cơ sở
	// ------------------------------------------------------------------

	public RateLimitSettingsResponse getRateLimitSettings(String token, UUID userId, UUID businessId) {
		requireOwnerOrAdmin(token, userId, businessId);
		List<RateLimitConfigRow> configs = repository.isEnabled() ? repository.findConfigs() : List.of();
		if (configs == null) {
			configs = List.of();
		}
		return new RateLimitSettingsResponse(businessId,
				resolveRpm(configs, businessId, PUBLIC_PATTERN, DEFAULT_PUBLIC_RPM),
				resolveRpm(configs, businessId, FEEDBACKS_PATTERN, DEFAULT_FEEDBACKS_RPM));
	}

	public RateLimitSettingsResponse updateRateLimitSettings(String token, UUID userId, UUID businessId,
			UpdateRateLimitRequest request) {
		requireOwnerOrAdmin(token, userId, businessId);
		repository.upsertConfig(businessId, PUBLIC_PATTERN, request.publicRequestsPerMinute());
		repository.upsertConfig(businessId, FEEDBACKS_PATTERN, request.feedbackRequestsPerMinute());
		invalidateCache();
		return getRateLimitSettings(token, userId, businessId);
	}

	public List<BlockedIpResponse> listBlockedIps(String token, UUID userId, UUID businessId) {
		requireOwnerOrAdmin(token, userId, businessId);
		List<BlockedIpRow> rows = repository.findBlockedIps(businessId);
		if (rows == null) {
			return List.of();
		}
		return rows.stream().map(BlockedIpResponse::from).toList();
	}

	public BlockedIpResponse blockIp(String token, UUID userId, UUID businessId, BlockIpRequest request) {
		requireOwnerOrAdmin(token, userId, businessId);
		String ip = request.ipAddress() == null ? "" : request.ipAddress().trim();
		if (ip.isBlank()) {
			throw ApiException.badRequest("INVALID_IP", "Địa chỉ IP không được để trống.");
		}
		OffsetDateTime blockedUntil = request.blockedForHours() != null
				? OffsetDateTime.now(clock).plusHours(request.blockedForHours())
				: null;
		Map<String, Object> values = new LinkedHashMap<>();
		values.put("business_id", businessId);
		values.put("ip_address", ip);
		values.put("reason", request.reason() == null || request.reason().isBlank() ? null : request.reason().trim());
		values.put("blocked_until", blockedUntil == null ? null : blockedUntil.toString());
		BlockedIpResponse created = BlockedIpResponse.from(repository.insertBlock(values));
		invalidateCache();
		return created;
	}

	public void unblockIp(String token, UUID userId, UUID businessId, UUID blockedIpId) {
		requireOwnerOrAdmin(token, userId, businessId);
		if (!repository.deleteBlock(blockedIpId, businessId)) {
			throw ApiException.notFound("BLOCKED_IP_NOT_FOUND", "Không tìm thấy IP bị chặn hoặc bạn không có quyền mở chặn.");
		}
		invalidateCache();
	}

	private void requireOwnerOrAdmin(String token, UUID userId, UUID businessId) {
		boolean allowed = accountRepository.findActiveMemberships(token, userId).stream()
			.anyMatch(membership -> businessId.equals(membership.businessId())
					&& ("OWNER".equals(membership.roleName()) || "ADMIN".equals(membership.roleName())));
		if (!allowed) {
			throw ApiException.forbidden("Chỉ Chủ cơ sở hoặc Quản trị viên mới được cấu hình chống gian lận cho cơ sở này.");
		}
	}

	private static int resolveRpm(List<RateLimitConfigRow> configs, UUID businessId, String pattern, int fallback) {
		return configs.stream()
			.filter(row -> row.enabled() && pattern.equals(row.pathPattern()))
			.filter(row -> businessId.equals(row.businessId()))
			.mapToInt(RateLimitConfigRow::requestsPerMinute)
			.findFirst()
			.orElseGet(() -> configs.stream()
				.filter(row -> row.enabled() && pattern.equals(row.pathPattern()) && row.businessId() == null)
				.mapToInt(RateLimitConfigRow::requestsPerMinute)
				.findFirst()
				.orElse(fallback));
	}

	// ------------------------------------------------------------------
	// Hỗ trợ RateLimitIpBlockFilter (fail-open khi chưa cấu hình CSDL)
	// ------------------------------------------------------------------

	public boolean isBlocked(String ip, UUID businessId) {
		if (ip == null || ip.isBlank() || !repository.isEnabled()) {
			return false;
		}
		OffsetDateTime now = OffsetDateTime.now(clock);
		// Bộ lọc chỉ bảo vệ các endpoint công khai nên lệnh chặn theo IP áp dụng
		// toàn cục trên các đường dẫn đó; business_id chỉ dùng để quản lý theo cơ sở.
		return activeBlocks().stream()
			.anyMatch(block -> ip.equals(block.ipAddress())
					&& (block.blockedUntil() == null || block.blockedUntil().isAfter(now)));
	}

	public EffectiveRateLimit resolveRateLimit(String path, UUID businessId) {
		if (!repository.isEnabled()) {
			return new EffectiveRateLimit(defaultPatternFor(path), defaultRpmFor(path), false);
		}
		List<RateLimitConfigRow> configs = activeConfigs();
		if (businessId != null) {
			for (RateLimitConfigRow row : configs) {
				if (row.enabled() && businessId.equals(row.businessId()) && matches(row.pathPattern(), path)) {
					return new EffectiveRateLimit(row.pathPattern(), row.requestsPerMinute(), true);
				}
			}
		}
		for (RateLimitConfigRow row : configs) {
			if (row.enabled() && row.businessId() == null && matches(row.pathPattern(), path)) {
				return new EffectiveRateLimit(row.pathPattern(), row.requestsPerMinute(), true);
			}
		}
		String pattern = defaultPatternFor(path);
		return new EffectiveRateLimit(pattern, defaultRpmFor(path), pattern != null);
	}

	public RateLimitDecision checkRateLimit(String ip, EffectiveRateLimit config) {
		if (!config.enabled() || config.requestsPerMinute() <= 0) {
			return new RateLimitDecision(true, 0);
		}
		String key = ip + "|" + config.pathPattern();
		Deque<Instant> hits = counters.computeIfAbsent(key, ignored -> new ArrayDeque<>());
		Instant now = Instant.now(clock);
		synchronized (hits) {
			while (!hits.isEmpty() && hits.peekFirst().isBefore(now.minusSeconds(60))) {
				hits.pollFirst();
			}
			if (hits.size() >= config.requestsPerMinute()) {
				long retry = hits.isEmpty() ? 1L
						: Math.max(1L, Duration.between(now, hits.peekFirst().plusSeconds(60)).getSeconds());
				return new RateLimitDecision(false, retry);
			}
			hits.addLast(now);
			return new RateLimitDecision(true, 0);
		}
	}

	public void invalidateCache() {
		synchronized (cacheLock) {
			configsLoadedAt = Instant.EPOCH;
			blocksLoadedAt = Instant.EPOCH;
		}
	}

	private List<RateLimitConfigRow> activeConfigs() {
		Instant now = Instant.now(clock);
		if (now.isBefore(configsLoadedAt.plusSeconds(CACHE_SECONDS))) {
			return cachedConfigs;
		}
		synchronized (cacheLock) {
			if (Instant.now(clock).isBefore(configsLoadedAt.plusSeconds(CACHE_SECONDS))) {
				return cachedConfigs;
			}
			try {
				List<RateLimitConfigRow> loaded = repository.findConfigs();
				cachedConfigs = loaded == null ? List.of() : List.copyOf(loaded);
			}
			catch (RuntimeException ex) {
				warnUnavailable(ex);
			}
			configsLoadedAt = Instant.now(clock);
			return cachedConfigs;
		}
	}

	private List<BlockedIpRow> activeBlocks() {
		Instant now = Instant.now(clock);
		if (now.isBefore(blocksLoadedAt.plusSeconds(CACHE_SECONDS))) {
			return cachedBlocks;
		}
		synchronized (cacheLock) {
			if (Instant.now(clock).isBefore(blocksLoadedAt.plusSeconds(CACHE_SECONDS))) {
				return cachedBlocks;
			}
			try {
				List<BlockedIpRow> loaded = repository.findActiveBlocks();
				cachedBlocks = loaded == null ? List.of() : List.copyOf(loaded);
			}
			catch (RuntimeException ex) {
				warnUnavailable(ex);
			}
			blocksLoadedAt = Instant.now(clock);
			return cachedBlocks;
		}
	}

	private void warnUnavailable(RuntimeException ex) {
		if (warnedUnavailable.compareAndSet(false, true)) {
			log.warn("Chưa đọc được cấu hình chống gian lận từ CSDL (đã chạy migration E19.1 chưa?): {}. "
					+ "Filter tạm thời bỏ qua kiểm tra.", ex.getMessage());
		}
	}

	static boolean matches(String pattern, String path) {
		if (pattern.endsWith("/**")) {
			String prefix = pattern.substring(0, pattern.length() - 3);
			return path.equals(prefix) || path.startsWith(prefix + "/");
		}
		return pattern.equals(path);
	}

	private static String defaultPatternFor(String path) {
		if (path.startsWith("/api/v1/public/")) {
			return PUBLIC_PATTERN;
		}
		if (path.startsWith("/api/v1/feedbacks/")) {
			return FEEDBACKS_PATTERN;
		}
		return null;
	}

	private static int defaultRpmFor(String path) {
		if (path.startsWith("/api/v1/public/")) {
			return DEFAULT_PUBLIC_RPM;
		}
		if (path.startsWith("/api/v1/feedbacks/")) {
			return DEFAULT_FEEDBACKS_RPM;
		}
		return 0;
	}

}
