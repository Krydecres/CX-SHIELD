package com.cxshield.backend.security;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import com.cxshield.backend.common.ApiException;

/**
 * Giới hạn số lần gọi API khôi phục mật khẩu theo IP (D6-01 · SCRUM-585).
 *
 * <p>
 * Bộ đếm nằm trong bộ nhớ tiến trình, đủ cho một instance backend. Giới hạn theo IP
 * chứ không theo email: nếu chặn theo email thì kẻ dò tài khoản chỉ cần thấy 429 là
 * biết email đó có thật, đúng lỗi cần tránh.
 */
@Component
public class RecoveryRequestThrottle {

	static final int MAX_REQUESTS_PER_WINDOW = 10;

	static final Duration WINDOW = Duration.ofMinutes(10);

	/** Số IP tối đa giữ trong bộ nhớ trước khi dọn mục đã hết hạn. */
	private static final int MAX_TRACKED_IPS = 5000;

	private final Map<String, Deque<Instant>> hits = new ConcurrentHashMap<>();

	private final Clock clock;

	@Autowired
	public RecoveryRequestThrottle() {
		this(Clock.systemUTC());
	}

	RecoveryRequestThrottle(Clock clock) {
		this.clock = clock;
	}

	/** Ném 429 khi IP đã vượt hạn mức trong cửa sổ trượt; ngược lại ghi nhận lượt gọi. */
	public void check(String clientIp) {
		String key = clientIp == null || clientIp.isBlank() ? "unknown" : clientIp;
		Instant now = clock.instant();
		Instant threshold = now.minus(WINDOW);
		pruneIfNeeded(threshold);
		Deque<Instant> window = hits.computeIfAbsent(key, ignored -> new ArrayDeque<>());
		synchronized (window) {
			while (!window.isEmpty() && window.peekFirst().isBefore(threshold)) {
				window.pollFirst();
			}
			if (window.size() >= MAX_REQUESTS_PER_WINDOW) {
				throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "TOO_MANY_REQUESTS",
						"Bạn đã yêu cầu khôi phục quá nhiều lần. Vui lòng thử lại sau ít phút.");
			}
			window.addLast(now);
		}
	}

	private void pruneIfNeeded(Instant threshold) {
		if (hits.size() <= MAX_TRACKED_IPS) {
			return;
		}
		hits.entrySet().removeIf(entry -> {
			Deque<Instant> window = entry.getValue();
			synchronized (window) {
				return window.isEmpty() || window.peekLast().isBefore(threshold);
			}
		});
	}

	/** Chỉ dùng cho test. */
	void reset() {
		hits.clear();
	}

}
