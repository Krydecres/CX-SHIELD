package com.cxshield.backend.referral;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.cxshield.backend.common.ApiException;
import com.cxshield.backend.referral.ReferralLandingDtos.ClaimReferralVoucherRequest;
import com.cxshield.backend.referral.ReferralLandingDtos.ClaimReferralVoucherResponse;
import com.cxshield.backend.referral.ReferralLandingDtos.ReferralLandingResponse;
import com.cxshield.backend.referral.ReferralLandingRepository.ReferralDetailRow;

/**
 * SCRUM-294 (E25.2 / M2-04): Unit test trang Landing Page nhận quà & phát hành voucher cho người được giới thiệu.
 */
class ReferralLandingServiceTest {

	private static final Instant NOW = Instant.parse("2026-12-15T03:00:00Z");
	private static final UUID BUSINESS_ID = UUID.randomUUID();
	private static final UUID BRANCH_ID = UUID.randomUUID();
	private static final UUID REFERRAL_ID = UUID.randomUUID();

	private ReferralLandingRepository repository;
	private ReferralLandingService service;

	@BeforeEach
	void setUp() {
		repository = new ReferralLandingRepository(null, true);
		repository.clearForTest();
		repository.putForTest(new ReferralDetailRow(
				REFERRAL_ID,
				"FRIEND2026",
				BUSINESS_ID,
				BRANCH_ID,
				UUID.randomUUID(),
				"PENDING",
				NOW.minusSeconds(3600),
				"Maison Coffee",
				"Chi nhánh Quận 1",
				"#1E3A8A",
				null,
				"Nguyễn Văn A",
				"0901234567"));
		service = new ReferralLandingService(repository, Clock.fixed(NOW, ZoneOffset.UTC));
	}

	@Test
	void openLandingRecordsClickAndReturnsBrandAndRewardInfo() {
		ReferralLandingResponse landing = service.openLanding("friend2026", "10.0.0.1", "Mozilla/5.0");

		assertThat(landing.code()).isEqualTo("FRIEND2026");
		assertThat(landing.businessName()).isEqualTo("Maison Coffee");
		assertThat(landing.referrerDisplayName()).isEqualTo("Nguyễn Văn A");
		assertThat(landing.totalClicks()).isEqualTo(1);
		assertThat(landing.totalClaims()).isEqualTo(0);

		ReferralLandingResponse secondOpen = service.openLanding("FRIEND2026", "10.0.0.2", "Safari");
		assertThat(secondOpen.totalClicks()).isEqualTo(2);
	}

	@Test
	void openLandingRejectsUnknownOrInvalidCode() {
		assertThatThrownBy(() -> service.openLanding("UNKNOWN999", "127.0.0.1", "UA"))
			.isInstanceOfSatisfying(ApiException.class, ex -> {
				assertThat(ex.getStatus().value()).isEqualTo(404);
				assertThat(ex.getCode()).isEqualTo("REFERRAL_NOT_FOUND");
			});

		assertThatThrownBy(() -> service.openLanding("bad code!!", "127.0.0.1", "UA"))
			.isInstanceOfSatisfying(ApiException.class, ex -> {
				assertThat(ex.getStatus().value()).isEqualTo(422);
				assertThat(ex.getCode()).isEqualTo("INVALID_REFERRAL_CODE");
			});
	}

	@Test
	void claimVoucherIssuesNewVoucherAndReturnsIdempotentlyForSamePhone() {
		ClaimReferralVoucherResponse first = service.claimVoucher("FRIEND2026",
				new ClaimReferralVoucherRequest("+84987654321", "Trần Thị B"), "10.0.0.5", "Chrome");

		assertThat(first.alreadyClaimed()).isFalse();
		assertThat(first.voucherCode()).startsWith("REF-");
		assertThat(first.businessName()).isEqualTo("Maison Coffee");
		assertThat(first.expiresAt()).isAfter(NOW);
		// SCRUM-636: bảng referrals phải cập nhật status từ PENDING sang CONVERTED sau khi nhận quà
		assertThat(repository.findReferralByCode("FRIEND2026")).isPresent();
		assertThat(repository.findReferralByCode("FRIEND2026").orElseThrow().status()).isEqualTo("CONVERTED");

		// Cùng số điện thoại (dạng 0987654321) bấm lại -> trả đúng voucher đã cấp, không phát trùng
		ClaimReferralVoucherResponse second = service.claimVoucher("FRIEND2026",
				new ClaimReferralVoucherRequest("0987654321", "Trần Thị B"), "10.0.0.5", "Chrome");

		assertThat(second.alreadyClaimed()).isTrue();
		assertThat(second.voucherCode()).isEqualTo(first.voucherCode());
		assertThat(second.voucherId()).isEqualTo(first.voucherId());
	}

	@Test
	void claimVoucherBlocksSelfReferralAndInvalidPhone() {
		assertThatThrownBy(() -> service.claimVoucher("FRIEND2026",
				new ClaimReferralVoucherRequest("+84901234567", "Chính chủ"), "10.0.0.1", "UA"))
			.isInstanceOfSatisfying(ApiException.class, ex -> {
				assertThat(ex.getStatus().value()).isEqualTo(422);
				assertThat(ex.getCode()).isEqualTo("SELF_REFERRAL_NOT_ALLOWED");
			});

		assertThatThrownBy(() -> service.claimVoucher("FRIEND2026",
				new ClaimReferralVoucherRequest("12345", "Sai SĐT"), "10.0.0.1", "UA"))
			.isInstanceOfSatisfying(ApiException.class, ex -> {
				assertThat(ex.getStatus().value()).isEqualTo(422);
				assertThat(ex.getCode()).isEqualTo("INVALID_PHONE");
			});

		assertThatThrownBy(() -> service.claimVoucher("FRIEND2026",
				new ClaimReferralVoucherRequest("   ", "Trống"), "10.0.0.1", "UA"))
			.isInstanceOfSatisfying(ApiException.class, ex -> {
				assertThat(ex.getStatus().value()).isEqualTo(422);
				assertThat(ex.getCode()).isEqualTo("PHONE_REQUIRED");
			});
	}
}
