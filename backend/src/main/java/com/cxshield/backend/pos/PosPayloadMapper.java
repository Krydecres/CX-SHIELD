package com.cxshield.backend.pos;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import com.fasterxml.jackson.databind.JsonNode;

/**
 * Đọc danh sách hoá đơn từ JSON của POS theo bảng ánh xạ trường (E10.1).
 * <p>
 * Đường dẫn trường dùng dấu chấm, {@code [*]} để duyệt mọi phần tử mảng, {@code [n]} để lấy phần tử thứ n;
 * so khớp tên khoá không phân biệt hoa thường (KiotViet webhook dùng PascalCase, API dùng camelCase).
 */
public final class PosPayloadMapper {

	/** Múi giờ dùng khi POS gửi thời gian không kèm độ lệch (KiotViet). */
	static final ZoneId DEFAULT_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

	private PosPayloadMapper() {
	}

	/** Một hoá đơn đã đọc được; {@code paidAt} null khi POS không gửi giờ thanh toán. */
	public record PosInvoice(String externalId, String invoiceCode, String tableCode, Instant paidAt, long amount,
			String customerPhone, String customerName, String status, String externalBranchId, JsonNode raw) {
	}

	/** Kết quả đọc: hoá đơn hợp lệ + các dòng bị bỏ qua kèm lý do. */
	public record ExtractResult(List<PosInvoice> invoices, List<String> skipped) {
	}

	public static ExtractResult extract(JsonNode root, Map<String, String> mapping, Instant now) {
		List<PosInvoice> invoices = new ArrayList<>();
		List<String> skipped = new ArrayList<>();
		if (root == null || root.isNull() || root.isMissingNode()) {
			skipped.add("Nội dung rỗng.");
			return new ExtractResult(invoices, skipped);
		}
		String itemsPath = value(mapping, "items");
		List<JsonNode> items = itemsPath.isBlank() ? flattenRoot(root) : resolve(root, itemsPath);
		Set<String> cancelled = cancelledValues(value(mapping, "cancelledValues"));
		int index = 0;
		for (JsonNode item : items) {
			index++;
			String code = text(item, value(mapping, "invoiceCode"));
			if (code == null) {
				skipped.add("Dòng " + index + ": thiếu mã hoá đơn.");
				continue;
			}
			String status = text(item, value(mapping, "status"));
			if (isCancelled(status, cancelled)) {
				skipped.add("Hoá đơn " + code + ": đã huỷ (trạng thái " + status + ").");
				continue;
			}
			Long amount = amount(item, value(mapping, "amount"));
			if (amount == null || amount < 0) {
				skipped.add("Hoá đơn " + code + ": số tiền không hợp lệ.");
				continue;
			}
			Instant paidAt = instant(item, value(mapping, "paidAt"));
			invoices.add(new PosInvoice(text(item, value(mapping, "externalId")), code,
					text(item, value(mapping, "tableCode")), paidAt, amount,
					normalizePhone(text(item, value(mapping, "customerPhone"))),
					text(item, value(mapping, "customerName")), status, text(item, value(mapping, "branchId")), item));
		}
		return new ExtractResult(invoices, skipped);
	}

	/** Lấy các nút theo đường dẫn; trả rỗng khi không có. */
	static List<JsonNode> resolve(JsonNode root, String path) {
		List<JsonNode> current = List.of(root);
		if (path == null || path.isBlank()) {
			return current;
		}
		for (String rawSegment : path.trim().split("\\.")) {
			String segment = rawSegment.trim();
			if (segment.isEmpty()) {
				continue;
			}
			String key = segment;
			String selector = null;
			int bracket = segment.indexOf('[');
			if (bracket >= 0 && segment.endsWith("]")) {
				key = segment.substring(0, bracket);
				selector = segment.substring(bracket + 1, segment.length() - 1).trim();
			}
			List<JsonNode> next = new ArrayList<>();
			for (JsonNode node : current) {
				JsonNode child = key.isEmpty() ? node : field(node, key);
				if (child == null || child.isNull() || child.isMissingNode()) {
					continue;
				}
				if (selector == null) {
					next.add(child);
				}
				else if (child.isArray()) {
					if ("*".equals(selector)) {
						child.forEach(next::add);
					}
					else {
						try {
							JsonNode element = child.get(Integer.parseInt(selector));
							if (element != null) {
								next.add(element);
							}
						}
						catch (NumberFormatException ignored) {
							// Chỉ hỗ trợ [*] hoặc chỉ số nguyên.
						}
					}
				}
			}
			current = next;
		}
		return current;
	}

	static String text(JsonNode item, String path) {
		if (path == null || path.isBlank()) {
			return null;
		}
		List<JsonNode> nodes = resolve(item, path);
		if (nodes.isEmpty()) {
			return null;
		}
		JsonNode node = nodes.get(0);
		if (node == null || node.isNull() || node.isMissingNode() || node.isContainerNode()) {
			return null;
		}
		String value = node.asText().trim();
		return value.isEmpty() ? null : value;
	}

	static Long amount(JsonNode item, String path) {
		if (path == null || path.isBlank()) {
			return null;
		}
		List<JsonNode> nodes = resolve(item, path);
		if (nodes.isEmpty() || nodes.get(0).isNull()) {
			return null;
		}
		JsonNode node = nodes.get(0);
		try {
			BigDecimal value = node.isNumber() ? node.decimalValue()
					: new BigDecimal(node.asText().trim().replace(",", ""));
			return value.setScale(0, RoundingMode.HALF_UP).longValueExact();
		}
		catch (NumberFormatException | ArithmeticException ex) {
			return null;
		}
	}

	static Instant instant(JsonNode item, String path) {
		if (path == null || path.isBlank()) {
			return null;
		}
		List<JsonNode> nodes = resolve(item, path);
		if (nodes.isEmpty() || nodes.get(0).isNull()) {
			return null;
		}
		JsonNode node = nodes.get(0);
		if (node.isNumber()) {
			long epoch = node.asLong();
			return epoch > 100_000_000_000L ? Instant.ofEpochMilli(epoch) : Instant.ofEpochSecond(epoch);
		}
		return parseInstant(node.asText());
	}

	static Instant parseInstant(String raw) {
		if (raw == null || raw.isBlank()) {
			return null;
		}
		String value = raw.trim();
		try {
			return OffsetDateTime.parse(value).toInstant();
		}
		catch (DateTimeParseException ignored) {
			// Thử dạng không có độ lệch múi giờ.
		}
		try {
			return Instant.parse(value);
		}
		catch (DateTimeParseException ignored) {
			// Thử tiếp.
		}
		try {
			return LocalDateTime.parse(value.replace(' ', 'T')).atZone(DEFAULT_ZONE).toInstant();
		}
		catch (DateTimeParseException ignored) {
			return null;
		}
	}

	/** Chuẩn hoá SĐT Việt Nam về dạng 0xxxxxxxxx; trả null khi không hợp lệ. */
	static String normalizePhone(String raw) {
		if (raw == null) {
			return null;
		}
		String digits = raw.replaceAll("[^0-9+]", "");
		if (digits.startsWith("+84")) {
			digits = "0" + digits.substring(3);
		}
		else if (digits.startsWith("84") && digits.length() == 11) {
			digits = "0" + digits.substring(2);
		}
		return digits.matches("0\\d{9,10}") ? digits : null;
	}

	private static List<JsonNode> flattenRoot(JsonNode root) {
		List<JsonNode> items = new ArrayList<>();
		if (root.isArray()) {
			root.forEach(items::add);
		}
		else {
			items.add(root);
		}
		return items;
	}

	private static JsonNode field(JsonNode node, String key) {
		if (!node.isObject()) {
			return null;
		}
		JsonNode exact = node.get(key);
		if (exact != null) {
			return exact;
		}
		Iterator<Map.Entry<String, JsonNode>> fields = node.fields();
		while (fields.hasNext()) {
			Map.Entry<String, JsonNode> entry = fields.next();
			if (entry.getKey().equalsIgnoreCase(key)) {
				return entry.getValue();
			}
		}
		return null;
	}

	private static Set<String> cancelledValues(String raw) {
		if (raw == null || raw.isBlank()) {
			return Set.of();
		}
		return java.util.Arrays.stream(raw.split(","))
				.map(value -> value.trim().toLowerCase(Locale.ROOT))
				.filter(value -> !value.isEmpty())
				.collect(Collectors.toSet());
	}

	private static boolean isCancelled(String status, Set<String> cancelled) {
		if (status == null || cancelled.isEmpty()) {
			return false;
		}
		return cancelled.contains("*") || cancelled.contains(status.toLowerCase(Locale.ROOT));
	}

	private static String value(Map<String, String> mapping, String key) {
		String value = mapping == null ? null : mapping.get(key);
		return value == null ? "" : value.trim();
	}

}
