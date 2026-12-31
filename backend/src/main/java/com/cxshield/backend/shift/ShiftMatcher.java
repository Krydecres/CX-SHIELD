package com.cxshield.backend.shift;

import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.UUID;

import com.cxshield.backend.shift.ShiftRepository.ShiftRow;

/**
 * Tìm ca chứa một thời điểm (giờ Việt Nam). Ca có giờ kết thúc nhỏ hơn giờ bắt đầu là ca qua đêm (vd. 22:00–06:00).
 * Khoảng của ca là [bắt đầu, kết thúc).
 */
public final class ShiftMatcher {

	public static final ZoneId VIETNAM = ZoneId.of("Asia/Ho_Chi_Minh");

	private ShiftMatcher() {
	}

	public static UUID match(List<ShiftRow> shifts, Instant instant) {
		if (instant == null || shifts == null || shifts.isEmpty()) {
			return null;
		}
		LocalTime time = instant.atZone(VIETNAM).toLocalTime();
		for (ShiftRow shift : shifts) {
			if (contains(shift.startTime(), shift.endTime(), time)) {
				return shift.id();
			}
		}
		return null;
	}

	public static boolean contains(String start, String end, LocalTime time) {
		LocalTime s = parse(start);
		LocalTime e = parse(end);
		if (s == null || e == null || s.equals(e)) {
			return false;
		}
		if (s.isBefore(e)) {
			return !time.isBefore(s) && time.isBefore(e);
		}
		return !time.isBefore(s) || time.isBefore(e);
	}

	/** Hai ca chồng giờ nhau nếu có một phút thuộc cả hai. */
	public static boolean overlaps(String start1, String end1, String start2, String end2) {
		LocalTime s1 = parse(start1);
		LocalTime s2 = parse(start2);
		if (s1 == null || s2 == null) {
			return false;
		}
		return contains(start1, end1, s2) || contains(start2, end2, s1);
	}

	public static LocalTime parse(String value) {
		if (value == null || value.isBlank()) {
			return null;
		}
		try {
			return LocalTime.parse(value.trim().length() == 4 ? "0" + value.trim() : value.trim());
		}
		catch (DateTimeParseException ex) {
			return null;
		}
	}

}
