package com.cxshield.backend.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;

/** SCRUM-615: trình kiểm tra định dạng IPv4/IPv6 dùng chung cho DTO và service. */
class IpAddressValidatorTest {

	@Test
	void acceptsValidIpv4Addresses() {
		for (String ip : List.of("0.0.0.0", "127.0.0.1", "192.168.1.1", "203.0.113.9", "255.255.255.255")) {
			assertThat(IpAddressValidator.isValidIpAddress(ip)).as(ip).isTrue();
			assertThat(IpAddressValidator.isValidIpv4(ip)).as(ip).isTrue();
		}
	}

	@Test
	void acceptsValidIpv6Addresses() {
		for (String ip : List.of("::", "::1", "2001:db8::1", "2001:0db8:85a3:0000:0000:8a2e:0370:7334",
				"fe80::1ff:fe23:4567:890a", "2001:DB8::FFFF", "::ffff:192.0.2.1", "1:2:3:4:5:6:192.0.2.1")) {
			assertThat(IpAddressValidator.isValidIpAddress(ip)).as(ip).isTrue();
		}
	}

	@Test
	void rejectsGarbageAndHostnames() {
		for (String ip : List.of("not-an-ip-abc", "example.com", "localhost", "abc", "1", "0x7f000001")) {
			assertThat(IpAddressValidator.isValidIpAddress(ip)).as(ip).isFalse();
		}
	}

	@Test
	void rejectsMalformedIpv4Addresses() {
		for (String ip : List.of("", " ", "1.2.3", "1.2.3.4.5", "999.1.1.1", "256.0.0.1", "01.2.3.4",
				"1.2.3.-1", "1.2.3.a", "1..2.3", ".1.2.3", "1.2.3.", "1.2.3.4:80")) {
			assertThat(IpAddressValidator.isValidIpAddress(ip)).as(ip).isFalse();
		}
		assertThat(IpAddressValidator.isValidIpAddress(null)).isFalse();
	}

	@Test
	void rejectsMalformedIpv6Addresses() {
		for (String ip : List.of("::ffff:999.1.1.1", "gggg::1", "12345::", "1::2::3", ":::",
				"1:2:3:4:5:6:7:8:9", "1:2:3:4:5:6:7", "fe80::1%eth0", ":", "1:2:", ":1:2", "12 34::1")) {
			assertThat(IpAddressValidator.isValidIpAddress(ip)).as(ip).isFalse();
		}
	}

}
