package com.cxshield.backend.security;

/**
 * SCRUM-615: kiểm tra định dạng IPv4/IPv6 chặt chẽ cho {@code blocked_ips} —
 * từ chối hostname/chuỗi rác thay vì ghi thẳng vào CSDL.
 *
 * <p>Không dùng {@code InetAddress.getByName} vì phương thức đó chấp nhận
 * hostname và các dạng rút gọn nguy hiểm ({@code "1"}, {@code "0x7f000001"},
 * phân giải DNS ngoài dự kiến). Parser tự viết chỉ chấp nhận dạng chuẩn:
 * IPv4 đủ 4 octet thập phân 0–255 (không số 0 đứng đầu thừa); IPv6 có/không
 * nén {@code ::} (tối đa một lần), mỗi nhóm 1–4 ký tự hex, và dạng nhúng
 * IPv4 ở 32 bit cuối ({@code ::ffff:192.0.2.1}). Zone id ({@code %eth0}) bị từ chối.</p>
 */
public final class IpAddressValidator {

	private IpAddressValidator() {
	}

	public static boolean isValidIpAddress(String value) {
		if (value == null) {
			return false;
		}
		String ip = value.trim();
		if (ip.isEmpty() || ip.length() > 45) {
			return false;
		}
		return isValidIpv4(ip) || isValidIpv6(ip);
	}

	public static boolean isValidIpv4(String value) {
		if (value == null || value.indexOf(':') >= 0) {
			return false;
		}
		String[] parts = value.split("\\.", -1);
		if (parts.length != 4) {
			return false;
		}
		for (String part : parts) {
			if (!isValidOctet(part)) {
				return false;
			}
		}
		return true;
	}

	private static boolean isValidOctet(String part) {
		if (part.isEmpty() || part.length() > 3) {
			return false;
		}
		// Không chấp nhận số 0 đứng đầu thừa ("01", "007") — chỉ "0" đơn lẻ.
		if (part.length() > 1 && part.charAt(0) == '0') {
			return false;
		}
		for (int i = 0; i < part.length(); i++) {
			if (!Character.isDigit(part.charAt(i))) {
				return false;
			}
		}
		int octet = Integer.parseInt(part);
		return octet <= 255;
	}

	public static boolean isValidIpv6(String value) {
		if (value == null || value.indexOf(':') < 0 || value.indexOf('%') >= 0) {
			return false;
		}
		String ip = value.trim();
		int doubleColon = ip.indexOf("::");
		if (doubleColon >= 0 && ip.indexOf("::", doubleColon + 2) >= 0) {
			return false; // chỉ một lần nén "::"
		}
		// Tách phần IPv4 nhúng ở cuối (nếu có) thành hai nhóm 16-bit giả định.
		boolean hasEmbeddedIpv4 = false;
		String ipv6Part = ip;
		int lastColon = ip.lastIndexOf(':');
		StringBuilder tail = new StringBuilder(ip.substring(lastColon + 1));
		if (tail.indexOf(".") >= 0) {
			if (!isValidOctetSequence(tail.toString())) {
				return false;
			}
			hasEmbeddedIpv4 = true;
			ipv6Part = ip.substring(0, lastColon + 1) + "0:0";
		}
		if (doubleColon >= 0) {
			String head = ipv6Part.substring(0, doubleColon);
			String rest = ipv6Part.substring(doubleColon + 2);
			int headGroups = countGroups(head);
			int restGroups = countGroups(rest);
			if (headGroups < 0 || restGroups < 0) {
				return false;
			}
			// "::" phải đại diện cho ít nhất một nhóm 16-bit bị nén.
			return headGroups + restGroups < 8;
		}
		return countGroups(ipv6Part) == 8;
	}

	private static boolean isValidOctetSequence(String value) {
		// value chứa dấu chấm -> phải là IPv4 đủ 4 octet hợp lệ.
		return isValidIpv4(value);
	}

	/** Đếm số nhóm 16-bit; trả -1 khi có nhóm không phải hex 1–4 ký tự. */
	private static int countGroups(String part) {
		if (part == null || part.isEmpty()) {
			return 0;
		}
		String[] groups = part.split(":", -1);
		int count = 0;
		for (String group : groups) {
			if (group.isEmpty() || group.length() > 4) {
				return -1;
			}
			for (int i = 0; i < group.length(); i++) {
				char c = group.charAt(i);
				boolean hex = (c >= '0' && c <= '9') || (c >= 'a' && c <= 'f') || (c >= 'A' && c <= 'F');
				if (!hex) {
					return -1;
				}
			}
			count++;
		}
		return count;
	}

}
