package com.cxshield.backend.common;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * SCRUM-592 / SCRUM-596 — kiểm tra URL người dùng nhập trước khi lưu.
 *
 * <p>
 * Các cột như {@code help_articles.video_url} hay {@code support_tickets.attachment_urls} được
 * render thẳng thành liên kết trên UI. Nếu backend nhận bất kỳ chuỗi nào, một giá trị như
 * {@code javascript:alert(1)} sẽ thành lỗ hổng XSS khi người khác bấm vào. Vì vậy chỉ chấp nhận
 * URL http/https có host hợp lệ.
 * </p>
 */
public final class ExternalUrlValidator {

	private ExternalUrlValidator() {
	}

	/**
	 * Trả về URL đã trim, hoặc {@code null} khi đầu vào rỗng.
	 * @throws ApiException 400 khi không phải URL http/https hợp lệ
	 */
	public static String requireHttpUrl(String rawUrl, String fieldLabel, String errorCode) {
		if (rawUrl == null || rawUrl.isBlank()) {
			return null;
		}
		String candidate = rawUrl.trim();
		URI uri;
		try {
			uri = new URI(candidate);
		}
		catch (URISyntaxException ex) {
			throw invalid(fieldLabel, errorCode);
		}
		String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
		if (!scheme.equals("http") && !scheme.equals("https")) {
			throw invalid(fieldLabel, errorCode);
		}
		if (uri.getHost() == null || uri.getHost().isBlank()) {
			throw invalid(fieldLabel, errorCode);
		}
		return candidate;
	}

	/**
	 * Kiểm tra từng URL trong danh sách, giữ nguyên thứ tự. Danh sách {@code null} trả về rỗng.
	 */
	public static List<String> requireHttpUrls(List<String> rawUrls, String fieldLabel, String errorCode) {
		if (rawUrls == null || rawUrls.isEmpty()) {
			return List.of();
		}
		List<String> sanitized = new ArrayList<>(rawUrls.size());
		for (String raw : rawUrls) {
			String url = requireHttpUrl(raw, fieldLabel, errorCode);
			if (url != null) {
				sanitized.add(url);
			}
		}
		return List.copyOf(sanitized);
	}

	private static ApiException invalid(String fieldLabel, String errorCode) {
		return ApiException.badRequest(errorCode,
				fieldLabel + " phải là đường dẫn bắt đầu bằng http:// hoặc https://.");
	}

}
