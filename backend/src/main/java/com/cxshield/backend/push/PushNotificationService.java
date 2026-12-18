package com.cxshield.backend.push;

import java.time.Clock;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import com.cxshield.backend.account.AccountRepository;
import com.cxshield.backend.account.AccountRepository.MembershipRow;
import com.cxshield.backend.common.ApiException;
import com.cxshield.backend.mobile.PushDeviceRepository;
import com.cxshield.backend.mobile.PushDeviceRepository.DeviceRow;
import com.cxshield.backend.push.PushNotificationRepository.AlertRow;
import com.cxshield.backend.push.PushNotificationRepository.PreferenceRow;
import com.cxshield.backend.push.PushNotificationRepository.PushRow;
import com.cxshield.backend.push.PushSender.PushMessage;

/**
 * E35.2 / X6-01 — thông báo đẩy có mức ưu tiên và deep link.
 *
 * <p>
 * Mỗi thông báo được ghi vào hộp thư của **từng người nhận** (fan-out), nhờ vậy
 * trạng thái đã đọc là riêng của mỗi người. Mức ưu tiên quyết định cách đẩy:
 * {@code URGENT} đi kênh riêng, có âm thanh, xuyên chế độ im lặng.
 */
@Service
public class PushNotificationService {

	private static final Logger log = LoggerFactory.getLogger(PushNotificationService.class);

	private static final int DEFAULT_LIMIT = 30;

	private static final int MAX_LIMIT = 100;

	private static final int MAX_TITLE = 160;

	private static final int MAX_BODY = 500;

	private static final int DEFAULT_DISPATCH_LIMIT = 50;

	/** Lỗi tạm được thử lại trong bao lâu trước khi bỏ cuộc. */
	private static final int RETRY_WINDOW_MINUTES = 10;

	private static final int LOOKBACK_HOURS = 6;

	private static final ZoneId ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

	private static final List<String> MANAGER_ROLES = List.of("OWNER", "BRANCH_MANAGER");

	/** E35.3 (M6-03): các loại thông báo chuẩn hỗ trợ lọc hộp thư và đặt giờ yên tĩnh riêng. */
	public static final List<String> STANDARD_CATEGORIES = List.of("COMPLAINT", "REVIEW", "SYSTEM", "BILLING");

	private static final Map<String, String> CATEGORY_LABELS = Map.of(
			"COMPLAINT", "Khiếu nại & góp ý 1–3 sao",
			"REVIEW", "Đánh giá công khai",
			"SYSTEM", "Cảnh báo hệ thống",
			"BILLING", "Thuê bao & hóa đơn");

	private static final java.util.regex.Pattern HH_MM_PATTERN = java.util.regex.Pattern
		.compile("^([01]\\d|2[0-3]):[0-5]\\d$");

	private final AccountRepository accountRepository;

	private final PushNotificationRepository repository;

	private final PushDeviceRepository devices;

	private final PushSender sender;

	private final Clock clock;

	@Autowired
	public PushNotificationService(AccountRepository accountRepository, PushNotificationRepository repository,
			PushDeviceRepository devices, PushSender sender) {
		this(accountRepository, repository, devices, sender, Clock.systemUTC());
	}

	PushNotificationService(AccountRepository accountRepository, PushNotificationRepository repository,
			PushDeviceRepository devices, PushSender sender, Clock clock) {
		this.accountRepository = accountRepository;
		this.repository = repository;
		this.devices = devices;
		this.sender = sender;
		this.clock = clock;
	}

	// --------------------------------------------------------------- hộp thư

	public InboxView inbox(String token, UUID userId, String filter, Integer limit) {
		return inbox(token, userId, filter, null, limit);
	}

	/** E35.3 (M6-03): hộp thư hỗ trợ lọc theo trạng thái (all / unread / pinned) và loại thông báo (category). */
	public InboxView inbox(String token, UUID userId, String filter, String category, Integer limit) {
		requireAvailable();
		List<UUID> businessIds = businessIds(token, userId);
		String normFilter = filter == null ? "" : filter.trim().toLowerCase(java.util.Locale.ROOT);
		boolean unreadOnly = "unread".equals(normFilter);
		boolean pinnedOnly = "pinned".equals(normFilter);
		String normCategory = normalizeCategoryFilter(category);
		List<PushRow> rows = repository.findForUser(userId, businessIds, unreadOnly, pinnedOnly, normCategory,
				clamp(limit));
		int unread = repository.countUnread(userId, businessIds);
		int pinnedCount = repository.countPinned(userId, businessIds);
		return new InboxView(unread, rows.size(), rows.stream().map(PushNotificationService::view).toList(),
				sender.isConfigured(), pinnedCount);
	}

	public int unreadCount(String token, UUID userId) {
		requireAvailable();
		return repository.countUnread(userId, businessIds(token, userId));
	}

	public PushView markRead(UUID userId, UUID notificationId) {
		requireAvailable();
		PushRow row = repository.findById(notificationId)
			.orElseThrow(() -> ApiException.notFound("PUSH_NOT_FOUND", "Không tìm thấy thông báo."));
		if (row.userId() != null && !row.userId().equals(userId)) {
			throw ApiException.forbidden("Thông báo này không phải của bạn.");
		}
		// SCRUM-616: thông báo phát chung (user_id NULL) chỉ người dùng là thành
		// viên ACTIVE của đúng cơ sở phát mới đánh dấu đọc được — trước đây bước
		// này bị bỏ qua nên user cơ sở A đọc được broadcast của cơ sở B (IDOR).
		if (row.userId() == null && !repository.isActiveMember(row.businessId(), userId)) {
			throw ApiException.forbidden("Thông báo này không thuộc cơ sở của bạn.");
		}
		if (row.readAt() == null) {
			repository.markRead(notificationId, OffsetDateTime.now(clock));
		}
		return view(repository.findById(notificationId).orElse(row));
	}

	public int markAllRead(String token, UUID userId) {
		requireAvailable();
		return repository.markAllRead(userId, businessIds(token, userId), OffsetDateTime.now(clock));
	}

	/** E35.3 (M6-03): Đánh dấu lại thông báo là chưa đọc để xử lý sau. */
	public PushView markUnread(UUID userId, UUID notificationId) {
		requireAvailable();
		PushRow row = requireAccessibleNotification(userId, notificationId);
		if (row.readAt() != null) {
			repository.markRead(notificationId, null);
		}
		return view(repository.findById(notificationId).orElse(row.withReadAt(null)));
	}

	/** E35.3 (M6-03): Ghim hoặc bỏ ghim một thông báo làm việc cần làm trong hộp thư. */
	public PushView togglePin(UUID userId, UUID notificationId, Boolean pinned) {
		requireAvailable();
		PushRow row = requireAccessibleNotification(userId, notificationId);
		boolean targetPinned = pinned != null ? pinned : (row.pinnedAt() == null);
		OffsetDateTime pinnedAt = targetPinned ? OffsetDateTime.now(clock) : null;
		repository.setPinned(notificationId, pinnedAt);
		return view(repository.findById(notificationId).orElse(row.withPinnedAt(pinnedAt)));
	}

	private PushRow requireAccessibleNotification(UUID userId, UUID notificationId) {
		PushRow row = repository.findById(notificationId)
			.orElseThrow(() -> ApiException.notFound("PUSH_NOT_FOUND", "Không tìm thấy thông báo."));
		if (row.userId() != null && !row.userId().equals(userId)) {
			throw ApiException.forbidden("Thông báo này không phải của bạn.");
		}
		if (row.userId() == null && !repository.isActiveMember(row.businessId(), userId)) {
			throw ApiException.forbidden("Thông báo này không thuộc cơ sở của bạn.");
		}
		return row;
	}

	// --------------------------------------------------------------- giờ yên tĩnh (E35.3)

	/** E35.3 (M6-03): Lấy danh sách cấu hình nhận thông báo & giờ yên tĩnh theo từng loại. */
	public List<NotificationPreferenceView> getPreferences(UUID userId) {
		Map<String, PreferenceRow> savedByCat = new java.util.HashMap<>();
		for (PreferenceRow row : repository.findAllPreferences(userId)) {
			if (row.category() != null && !row.category().isBlank()) {
				savedByCat.put(row.category().trim().toUpperCase(java.util.Locale.ROOT), row);
			}
		}
		List<NotificationPreferenceView> result = new ArrayList<>();
		for (String category : STANDARD_CATEGORIES) {
			PreferenceRow pref = savedByCat.get(category);
			boolean pushEnabled = pref == null || !Boolean.FALSE.equals(pref.pushEnabled());
			String quietFrom = pref == null ? null : formatTimeShort(pref.quietFrom());
			String quietTo = pref == null ? null : formatTimeShort(pref.quietTo());
			int minPriority = pref == null || pref.minPriority() == null ? 1 : pref.minPriority();
			boolean quietNow = pref != null && inQuietHours(pref);
			result.add(new NotificationPreferenceView(category, CATEGORY_LABELS.getOrDefault(category, category),
					pushEnabled, quietFrom, quietTo, minPriority, quietNow));
		}
		return result;
	}

	/** E35.3 (M6-03): Lưu cấu hình giờ yên tĩnh & mức ưu tiên cho từng loại thông báo. */
	public List<NotificationPreferenceView> savePreferences(UUID userId, UpdatePreferencesRequest request) {
		if (request == null || request.preferences() == null || request.preferences().isEmpty()) {
			throw ApiException.badRequest("PREFERENCES_REQUIRED", "Danh sách cấu hình thông báo không được để trống.");
		}
		for (PreferenceItemRequest item : request.preferences()) {
			if (item == null || item.category() == null || item.category().isBlank()) {
				throw ApiException.badRequest("INVALID_CATEGORY", "Loại thông báo không được để trống.");
			}
			String category = item.category().trim().toUpperCase(java.util.Locale.ROOT);
			if (!STANDARD_CATEGORIES.contains(category)) {
				throw ApiException.badRequest("INVALID_CATEGORY", "Loại thông báo không hợp lệ: " + item.category());
			}
			int minPriority = item.minPriority() == null ? 1 : item.minPriority();
			if (minPriority < 0 || minPriority > 2) {
				throw ApiException.unprocessable("INVALID_MIN_PRIORITY",
						"Mức ưu tiên tối thiểu phải từ 0 đến 2.");
			}
			String quietFrom = normalizeQuietTime(item.quietFrom());
			String quietTo = normalizeQuietTime(item.quietTo());
			if ((quietFrom == null) != (quietTo == null)) {
				throw ApiException.unprocessable("INVALID_QUIET_HOURS",
						"Vui lòng nhập đầy đủ cả giờ bắt đầu và giờ kết thúc cho giờ yên tĩnh.");
			}
			if (quietFrom != null && quietFrom.equals(quietTo)) {
				throw ApiException.unprocessable("INVALID_QUIET_HOURS",
						"Giờ bắt đầu và giờ kết thúc giờ yên tĩnh không được trùng nhau.");
			}
			boolean pushEnabled = item.pushEnabled() == null || item.pushEnabled();
			repository.upsertPreference(userId, category, pushEnabled, quietFrom, quietTo, minPriority);
		}
		return getPreferences(userId);
	}

	private static String normalizeCategoryFilter(String category) {
		if (category == null || category.isBlank() || "all".equalsIgnoreCase(category.trim())) {
			return null;
		}
		return category.trim().toUpperCase(java.util.Locale.ROOT);
	}

	private static String normalizeQuietTime(String raw) {
		if (raw == null || raw.isBlank()) {
			return null;
		}
		String trimmed = raw.trim();
		if (trimmed.length() == 8 && trimmed.charAt(2) == ':' && trimmed.charAt(5) == ':') {
			trimmed = trimmed.substring(0, 5);
		}
		if (!HH_MM_PATTERN.matcher(trimmed).matches()) {
			throw ApiException.unprocessable("INVALID_QUIET_HOURS",
					"Định dạng giờ yên tĩnh không hợp lệ (dùng HH:mm, ví dụ 22:00).");
		}
		return trimmed;
	}

	private static String formatTimeShort(String raw) {
		if (raw == null || raw.isBlank()) {
			return null;
		}
		String trimmed = raw.trim();
		return trimmed.length() >= 5 ? trimmed.substring(0, 5) : trimmed;
	}

	/**
	 * Xoá một thông báo khỏi hộp thư của người dùng. Chỉ xoá được thông báo riêng
	 * của chính mình; thông báo phát chung (user_id NULL) thuộc về toàn cơ sở nên
	 * không một cá nhân nào xoá thay được.
	 */
	public void delete(UUID userId, UUID notificationId) {
		requireAvailable();
		PushRow row = repository.findById(notificationId)
			.orElseThrow(() -> ApiException.notFound("PUSH_NOT_FOUND", "Không tìm thấy thông báo."));
		if (row.userId() == null || !row.userId().equals(userId)) {
			throw ApiException.forbidden("Chỉ có thể xoá thông báo của chính bạn.");
		}
		repository.softDelete(notificationId, OffsetDateTime.now(clock));
	}

	// --------------------------------------------------------------- tạo mới

	/**
	 * Tạo thông báo và phát cho từng người nhận. Người gọi phải là chủ cơ sở hoặc
	 * quản lý chi nhánh của {@code businessId}.
	 */
	public List<PushView> create(String token, UUID actorId, CreateRequest request) {
		requireAvailable();
		if (request == null || request.businessId() == null) {
			throw ApiException.badRequest("BUSINESS_REQUIRED", "Thiếu cơ sở nhận thông báo.");
		}
		requireManager(token, actorId, request.businessId());
		String title = requireText(request.title(), "TITLE_REQUIRED", "Vui lòng nhập tiêu đề thông báo.", MAX_TITLE);
		String body = requireText(request.body(), "BODY_REQUIRED", "Vui lòng nhập nội dung thông báo.", MAX_BODY);
		String priority = normalizePriority(request.priority());
		String category = request.category() == null || request.category().isBlank() ? "COMPLAINT"
				: request.category().trim().toUpperCase(java.util.Locale.ROOT);
		String deepLink = resolveDeepLink(request);

		// SCRUM-616: thông báo nhắm tới một người cụ thể phải kiểm tra người nhận
		// là thành viên ACTIVE của cơ sở — tuyệt đối không tạo thông báo chéo cơ sở.
		if (request.userId() != null
				&& !repository.isActiveMember(request.businessId(), request.userId())) {
			throw ApiException.unprocessable("RECIPIENT_NOT_IN_BUSINESS",
					"Người nhận không thuộc cơ sở này.");
		}

		List<UUID> recipients = request.userId() != null ? List.of(request.userId())
				: repository.findActiveMemberIds(request.businessId());
		if (recipients.isEmpty()) {
			throw ApiException.badRequest("NO_RECIPIENT", "Cơ sở chưa có thành viên đang hoạt động để nhận thông báo.");
		}

		OffsetDateTime now = OffsetDateTime.now(clock);
		List<PushView> created = new ArrayList<>();
		for (UUID recipient : recipients) {
			PushRow row = new PushRow(UUID.randomUUID(), request.businessId(), request.branchId(), recipient, category,
					priority, title, body, deepLink, request.sourceType(), request.sourceId(), null, null, null, now);
			created.add(view(repository.insert(row)));
		}
		dispatchPending(DEFAULT_DISPATCH_LIMIT);
		return created;
	}

	// --------------------------------------------------------------- gửi đi

	/**
	 * Đẩy các thông báo chưa gửi tới thiết bị. Chưa cấu hình FCM thì không làm gì
	 * và **không** đánh dấu đã đẩy — thông báo chờ sẵn trong hộp thư.
	 */
	public DispatchResult dispatchPending(int limit) {
		if (!sender.isConfigured()) {
			return new DispatchResult(0, 0, 0, sender.name(), "Chưa cấu hình FCM.");
		}
		List<PushRow> rows = repository.findPendingPush(limit <= 0 ? DEFAULT_DISPATCH_LIMIT : limit);
		OffsetDateTime now = OffsetDateTime.now(clock);
		int delivered = 0;
		int failed = 0;
		for (PushRow row : rows) {
			List<UUID> recipients = row.userId() != null ? List.of(row.userId())
					: repository.findActiveMemberIds(row.businessId());
			int sent = 0;
			String error = null;
			boolean transientFailure = false;
			boolean permanentFailure = false;
			for (UUID recipient : recipients) {
				if (!shouldDeliver(recipient, row)) {
					continue;
				}
				for (DeviceRow device : devices.findActive(recipient)) {
					if (device.pushToken() == null || device.pushToken().isBlank()) {
						continue;
					}
					try {
						sender.send(device.pushToken(), message(row));
						sent++;
					}
					catch (PushSendException ex) {
						error = ex.getMessage();
						failed++;
						if (ex.tokenRejected()) {
							// Token chết vĩnh viễn (app bị gỡ, dữ liệu bị xoá). Thu hồi để
							// nhịp đẩy không gọi FCM cho đúng token này mỗi phút một lần.
							permanentFailure = true;
							devices.revokeById(device.id(), now);
						}
						else if (isTransient(ex)) {
							transientFailure = true;
						}
						else {
							permanentFailure = true;
						}
						log.warn("Không đẩy được thông báo {} tới thiết bị {}: {}", row.id(), device.id(),
								ex.getMessage());
					}
				}
			}
			delivered += sent;
			if (sent > 0) {
				repository.markPushed(row.id(), now, null);
				continue;
			}
			String note = error != null ? error : "Không có thiết bị nhận.";
			// Mạng đứt hoặc FCM trả 5xx/429 là lỗi tạm. Đánh dấu "đã gửi" luôn
			// thì một cái khẩn sẽ mất im lặng, nên cứ để pushed_at trống cho vòng
			// sau thử lại. Giới hạn 10 phút để không quét vô hạn nếu FCM hỏng cấu hình.
			if (error != null && transientFailure && !permanentFailure && row.createdAt() != null
					&& row.createdAt().isAfter(now.minusMinutes(RETRY_WINDOW_MINUTES))) {
				log.info("Sẽ thử lại thông báo {} ở vòng sau: {}", row.id(), error);
				continue;
			}
			repository.markPushed(row.id(), now, note);
		}
		return new DispatchResult(rows.size(), delivered, failed, sender.name(), null);
	}

	/** Mạng đứt (status 0) và lỗi máy chủ / quá tải FCM là lỗi có thể hết sau. */
	private static boolean isTransient(PushSendException ex) {
		int status = ex.status();
		return status == 0 || status == 429 || status >= 500;
	}

	// --------------------------------------------------------------- nội bộ

	/**
	 * Đồng bộ cảnh báo mới từ nhật ký N4 sang hộp thư đẩy.
	 *
	 * <p>
	 * Chỉ **đọc** bảng {@code notifications} của Người 4. Mỗi sự cố sinh nhiều dòng
	 * (mỗi kênh một dòng) nên gom theo {@code feedback_id}; mỗi thành viên nhận đúng
	 * một thông báo cho mỗi sự cố.
	 *
	 * @return số dòng hộp thư mới tạo
	 */
	public int mirrorAlerts(int limit) {
		if (!repository.isAvailable()) {
			return 0;
		}
		OffsetDateTime since = OffsetDateTime.now(clock).minusHours(LOOKBACK_HOURS);
		List<AlertRow> alerts = repository.findRecentAlerts(since, limit);
		if (alerts.isEmpty()) {
			return 0;
		}
		int created = 0;
		java.util.Set<UUID> handled = new java.util.HashSet<>();
		for (AlertRow alert : alerts) {
			if (alert.feedbackId() == null || alert.businessId() == null || !handled.add(alert.feedbackId())) {
				continue;
			}
			String priority = alert.severity() != null && alert.severity() >= 2 ? "URGENT" : "NORMAL";
			String body = alert.content() == null || alert.content().isBlank() ? "Có góp ý mới cần xử lý."
					: alert.content();
			OffsetDateTime now = OffsetDateTime.now(clock);
			for (UUID recipient : repository.findActiveMemberIds(alert.businessId())) {
				if (repository.existsBySource("ALERT", alert.feedbackId(), recipient)) {
					continue;
				}
				repository.insert(new PushRow(UUID.randomUUID(), alert.businessId(), alert.branchId(), recipient,
						"COMPLAINT", priority, "Có góp ý mới cần xử lý", body, "/complaints/" + alert.feedbackId(),
						"ALERT", alert.feedbackId(), null, null, null, now));
				created++;
			}
		}
		return created;
	}

	private boolean shouldDeliver(UUID userId, PushRow row) {
		Optional<PreferenceRow> preference = repository.findPreference(userId, row.category());
		if (preference.isEmpty()) {
			return true;
		}
		PreferenceRow pref = preference.get();
		if (Boolean.FALSE.equals(pref.pushEnabled())) {
			return false;
		}
		int minPriority = pref.minPriority() == null ? 0 : pref.minPriority();
		if (priorityValue(row.priority()) < minPriority) {
			return false;
		}
		// Giờ yên tĩnh: chỉ ca khẩn mới xuyên qua.
		if (!row.urgent() && inQuietHours(pref)) {
			return false;
		}
		return true;
	}

	private boolean inQuietHours(PreferenceRow preference) {
		LocalTime from = parseTime(preference.quietFrom());
		LocalTime to = parseTime(preference.quietTo());
		if (from == null || to == null) {
			return false;
		}
		LocalTime now = LocalTime.now(clock.withZone(ZONE));
		if (from.equals(to)) {
			return false;
		}
		if (from.isBefore(to)) {
			return !now.isBefore(from) && now.isBefore(to);
		}
		// Qua nửa đêm, ví dụ 22:00 → 07:00.
		return !now.isBefore(from) || now.isBefore(to);
	}

	private static LocalTime parseTime(String value) {
		if (value == null || value.isBlank()) {
			return null;
		}
		try {
			return LocalTime.parse(value.length() > 8 ? value.substring(0, 8) : value);
		}
		catch (RuntimeException ex) {
			return null;
		}
	}

	private static int priorityValue(String priority) {
		return "URGENT".equalsIgnoreCase(priority) ? 2 : 1;
	}

	private static PushMessage message(PushRow row) {
		return new PushMessage(row.title(), row.body(), row.deepLink(), row.urgent(),
				Map.of("notificationId", row.id().toString(), "category", row.category(),
						"sourceType", row.sourceType() == null ? "" : row.sourceType(),
						"sourceId", row.sourceId() == null ? "" : row.sourceId().toString()));
	}

	private static String resolveDeepLink(CreateRequest request) {
		if (request.deepLink() != null && !request.deepLink().isBlank()) {
			return request.deepLink().trim();
		}
		if (request.sourceId() == null) {
			return null;
		}
		if ("COMPLAINT".equalsIgnoreCase(request.sourceType())) {
			return "/complaints/" + request.sourceId();
		}
		if ("REVIEW".equalsIgnoreCase(request.sourceType())) {
			return "/reviews";
		}
		return null;
	}

	private static String normalizePriority(String value) {
		return "URGENT".equalsIgnoreCase(value == null ? "" : value.trim()) ? "URGENT" : "NORMAL";
	}

	private static String requireText(String value, String code, String message, int max) {
		if (value == null || value.isBlank()) {
			throw ApiException.badRequest(code, message);
		}
		String text = value.trim();
		if (text.length() > max) {
			throw ApiException.unprocessable("TEXT_TOO_LONG", "Nội dung không được vượt quá " + max + " ký tự.");
		}
		return text;
	}

	private void requireManager(String token, UUID actorId, UUID businessId) {
		boolean allowed = accountRepository.findActiveMemberships(token, actorId)
			.stream()
			.filter(membership -> businessId.equals(membership.businessId()))
			.anyMatch(membership -> MANAGER_ROLES.contains(membership.roleName()));
		if (!allowed) {
			throw new ApiException(HttpStatus.FORBIDDEN, "PUSH_FORBIDDEN",
					"Chỉ chủ cơ sở hoặc quản lý chi nhánh mới được gửi thông báo.");
		}
	}

	private List<UUID> businessIds(String token, UUID userId) {
		List<UUID> ids = accountRepository.findActiveMemberships(token, userId)
			.stream()
			.map(MembershipRow::businessId)
			.filter(java.util.Objects::nonNull)
			.distinct()
			.toList();
		if (ids.isEmpty()) {
			throw ApiException.forbidden("Tài khoản chưa thuộc cơ sở nào đang hoạt động.");
		}
		return ids;
	}

	private void requireAvailable() {
		if (!repository.isAvailable()) {
			throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "E352_MIGRATION_REQUIRED",
					"Chưa chạy database/n6_e35_2_push_notifications.sql nên chưa có hộp thư thông báo.");
		}
	}

	private static int clamp(Integer limit) {
		if (limit == null) {
			return DEFAULT_LIMIT;
		}
		return Math.max(1, Math.min(limit, MAX_LIMIT));
	}

	private static PushView view(PushRow row) {
		return new PushView(row.id(), row.title(), row.body(), row.category(), row.priority(), row.deepLink(),
				row.sourceType(), row.sourceId(), row.readAt() != null, row.createdAt(), row.readAt(),
				row.pinnedAt() != null, row.pinnedAt());
	}

	// --------------------------------------------------------------- record

	public record InboxView(int unread, int total, List<PushView> items, boolean pushEnabled, int pinnedCount) {
		public InboxView(int unread, int total, List<PushView> items, boolean pushEnabled) {
			this(unread, total, items, pushEnabled, 0);
		}
	}

	public record PushView(UUID id, String title, String body, String category, String priority, String deepLink,
			String sourceType, UUID sourceId, boolean read, OffsetDateTime createdAt, OffsetDateTime readAt,
			boolean pinned, OffsetDateTime pinnedAt) {
		public PushView(UUID id, String title, String body, String category, String priority, String deepLink,
				String sourceType, UUID sourceId, boolean read, OffsetDateTime createdAt, OffsetDateTime readAt) {
			this(id, title, body, category, priority, deepLink, sourceType, sourceId, read, createdAt, readAt, false,
					null);
		}
	}

	public record PinRequest(Boolean pinned) {
	}

	public record NotificationPreferenceView(String category, String label, boolean pushEnabled, String quietFrom,
			String quietTo, int minPriority, boolean inQuietHoursNow) {
	}

	public record PreferenceItemRequest(String category, Boolean pushEnabled, String quietFrom, String quietTo,
			Integer minPriority) {
	}

	public record UpdatePreferencesRequest(List<PreferenceItemRequest> preferences) {
	}

	public record CreateRequest(UUID businessId, UUID branchId, UUID userId, String category, String priority,
			String title, String body, String deepLink, String sourceType, UUID sourceId) {
	}

	public record DispatchResult(int scanned, int delivered, int failed, String sender, String note) {
	}
}
