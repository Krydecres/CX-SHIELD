package com.cxshield.backend.shift;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.cxshield.backend.shift.ShiftRepository.ShiftRow;

class ShiftMatcherTest {

	private static final UUID MORNING = UUID.randomUUID();
	private static final UUID NIGHT = UUID.randomUUID();
	private static final List<ShiftRow> SHIFTS = List.of(
			new ShiftRow(MORNING, null, "Ca sáng", "06:00", "14:00", null, null),
			new ShiftRow(NIGHT, null, "Ca đêm", "22:00", "06:00", null, null));

	@Test
	void matchesByVietnamTimeIncludingOvernightShift() {
		assertThat(ShiftMatcher.match(SHIFTS, Instant.parse("2026-12-17T00:00:00Z"))).isEqualTo(MORNING); // 07:00
		assertThat(ShiftMatcher.match(SHIFTS, Instant.parse("2026-12-17T16:30:00Z"))).isEqualTo(NIGHT); // 23:30
		assertThat(ShiftMatcher.match(SHIFTS, Instant.parse("2026-12-17T20:00:00Z"))).isEqualTo(NIGHT); // 03:00
		assertThat(ShiftMatcher.match(SHIFTS, Instant.parse("2026-12-17T09:00:00Z"))).isNull(); // 16:00
		assertThat(ShiftMatcher.match(SHIFTS, null)).isNull();
	}

	@Test
	void startInclusiveEndExclusive() {
		assertThat(ShiftMatcher.contains("06:00", "14:00", LocalTime.of(6, 0))).isTrue();
		assertThat(ShiftMatcher.contains("06:00", "14:00", LocalTime.of(14, 0))).isFalse();
		assertThat(ShiftMatcher.contains("22:00", "06:00", LocalTime.of(6, 0))).isFalse();
		assertThat(ShiftMatcher.contains("10:00", "10:00", LocalTime.of(10, 0))).isFalse();
	}

	@Test
	void detectsOverlapAndAllowsTouchingShifts() {
		assertThat(ShiftMatcher.overlaps("06:00", "14:00", "13:00", "22:00")).isTrue();
		assertThat(ShiftMatcher.overlaps("06:00", "14:00", "14:00", "22:00")).isFalse();
		assertThat(ShiftMatcher.overlaps("22:00", "06:00", "05:00", "08:00")).isTrue();
		assertThat(ShiftMatcher.overlaps("22:00", "06:00", "06:00", "14:00")).isFalse();
		assertThat(ShiftMatcher.overlaps("08:00", "12:00", "06:00", "14:00")).isTrue();
	}

	@Test
	void parsesShortAndInvalidTimes() {
		assertThat(ShiftMatcher.parse("6:30")).isEqualTo(LocalTime.of(6, 30));
		assertThat(ShiftMatcher.parse("25:00")).isNull();
		assertThat(ShiftMatcher.parse("")).isNull();
	}

}
