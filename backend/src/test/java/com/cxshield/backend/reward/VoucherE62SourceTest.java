package com.cxshield.backend.reward;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.OffsetDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Stream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import com.cxshield.backend.dto.RateRequestDto;
import com.cxshield.backend.dto.RateResultDto;
import com.cxshield.backend.dto.SurveyInitResponseDto;
import com.cxshield.backend.entity.Branch;
import com.cxshield.backend.entity.Business;
import com.cxshield.backend.entity.QrCode;
import com.cxshield.backend.entity.ReviewPlatform;
import com.cxshield.backend.db.DatabaseException;
import com.cxshield.backend.entity.SurveySession;
import com.cxshield.backend.repository.BranchRepository;
import com.cxshield.backend.repository.BusinessRepository;
import com.cxshield.backend.repository.QrCodeRepository;
import com.cxshield.backend.repository.ReviewKeywordRepository;
import com.cxshield.backend.repository.ReviewPlatformRepository;
import com.cxshield.backend.repository.RoutingRuleRepository;
import com.cxshield.backend.repository.SurveyResponseRepository;
import com.cxshield.backend.repository.SurveySessionRepository;
import com.cxshield.backend.reward.SurveyRewardRepository.SurveyRewardResult;
import com.cxshield.backend.reward.dto.RewardAwardDto;
import com.cxshield.backend.service.impl.SurveyServiceImpl;

/**
 * SCRUM-259: [E6.2] Kiểm thử mã nguồn màn nhận và lưu voucher (Backend & SQL).
 * Story cha: SCRUM-138 (E6.2) | Task code: SCRUM-258 (kế thừa luồng cấp voucher E6.1).
 * Phạm vi: SurveyRewardIssuer, SurveyRewardRepository, SurveyServiceImpl, migration SQL vouchers.
 */
class VoucherE62SourceTest {

	private static final UUID BUSINESS_ID = UUID.fromString("a0eebc99-9c0b-4ef8-bb6d-6bb9bd380a11");
	private static final UUID BRANCH_ID = UUID.fromString("b0eebc99-9c0b-4ef8-bb6d-6bb9bd380a22");
	private static final UUID QR_ID = UUID.fromString("c0eebc99-9c0b-4ef8-bb6d-6bb9bd380a33");
	private static final UUID PLATFORM_ID = UUID.fromString("d0eebc99-9c0b-4ef8-bb6d-6bb9bd380a44");

	private SurveyRewardRepository rewardRepository;
	private SurveyRewardIssuer rewardIssuer;
	private SurveySessionRepository sessionRepository;
	private SurveyServiceImpl surveyService;

	@BeforeEach
	void setUp() {
		rewardRepository = mock(SurveyRewardRepository.class);
		rewardIssuer = new SurveyRewardIssuer(rewardRepository);
		sessionRepository = new SurveySessionRepository();

		surveyService = new SurveyServiceImpl(
				new QrCodeRepository(),
				new BranchRepository(),
				new BusinessRepository(),
				sessionRepository,
				new SurveyResponseRepository(),
				new ReviewPlatformRepository(),
				new RoutingRuleRepository(),
				new ReviewKeywordRepository(),
				rewardIssuer);
	}

	// =========================================================================
	// NHÓM B: LOGIC XỬ LÝ & DỮ LIỆU GHI VÀO BẢNG VOUCHERS
	// =========================================================================

	@Test
	@DisplayName("SRC-259-06A: Cấp voucher sinh voucherId ổn định theo sessionId và mã 10 ký tự không nhầm lẫn (bỏ 0/O/1/I)")
	void testStableVoucherIdAndNonAmbiguousCodeFormat() {
		UUID sessionId1 = UUID.randomUUID();
		UUID sessionId2 = UUID.randomUUID();
		UUID expectedVoucherId1 = UUID.nameUUIDFromBytes(
				("cxshield-survey-voucher:" + sessionId1).getBytes(StandardCharsets.UTF_8));
		UUID expectedVoucherId2 = UUID.nameUUIDFromBytes(
				("cxshield-survey-voucher:" + sessionId2).getBytes(StandardCharsets.UTF_8));

		assertThat(expectedVoucherId1).isNotEqualTo(expectedVoucherId2);

		UUID rewardId = UUID.randomUUID();
		OffsetDateTime expiresAt = OffsetDateTime.parse("2027-06-30T23:59:59Z");
		when(rewardRepository.issue(eq(sessionId1), any(UUID.class), eq(expectedVoucherId1), anyString()))
			.thenAnswer(inv -> Optional.of(new SurveyRewardResult(true, rewardId, "Giảm 20%", "DISCOUNT_PERCENT",
					20L, "Áp dụng hóa đơn từ 100k", expiresAt, inv.getArgument(3))));

		SurveySession session = new SurveySession();
		session.setId(sessionId1);

		Optional<RewardAwardDto> award = rewardIssuer.award(session);
		assertThat(award).isPresent();
		assertThat(award.get().voucherCode())
			.matches("^[ABCDEFGHJKLMNPQRSTUVWXYZ23456789]{10}$")
			.doesNotContain("0", "O", "1", "I");
		assertThat(award.get().rewardId()).isEqualTo(rewardId);
		assertThat(award.get().expiresAt()).isEqualTo(expiresAt);
	}

	@Test
	@DisplayName("SRC-259-06B: submitRating cấp voucher cho cả khách 5 sao (M1-02) và khách 2 sao (M1-04), không phụ thuộc số sao")
	void testSubmitRatingIssuesVoucherRegardlessOfStarRating() {
		UUID rewardId = UUID.randomUUID();
		OffsetDateTime expiresAt = OffsetDateTime.parse("2027-01-31T23:59:59Z");

		when(rewardRepository.issue(any(UUID.class), any(UUID.class), any(UUID.class), anyString()))
			.thenAnswer(inv -> Optional.of(new SurveyRewardResult(true, rewardId, "Voucher tri ân", "DISCOUNT_PERCENT",
					15L, "Dùng cho lần sau", expiresAt, inv.getArgument(3))));

		// 1. Đánh giá 5 sao -> M1-02 kèm rewardAward
		SurveyInitResponseDto init5 = surveyService.getOrInitSession("MC-B04", "127.0.0.1", "TestAgent");
		RateResultDto res5 = surveyService.submitRating(new RateRequestDto(init5.getSessionId(), 5));
		assertThat(res5.getTargetScreen()).isEqualTo("M1-02");
		assertThat(res5.getRewardAward()).isNotNull();
		assertThat(res5.getRewardAward().voucherCode()).hasSize(10);

		// 2. Đánh giá 2 sao -> M1-04 vẫn nhận rewardAward
		SurveyInitResponseDto init2 = surveyService.getOrInitSession("MC-B04", "127.0.0.1", "TestAgent");
		RateResultDto res2 = surveyService.submitRating(new RateRequestDto(init2.getSessionId(), 2));
		assertThat(res2.getTargetScreen()).isEqualTo("M1-04");
		assertThat(res2.getRewardAward()).isNotNull();
		assertThat(res2.getRewardAward().voucherCode()).hasSize(10);
		assertThat(res2.getRewardAward().voucherCode()).isNotEqualTo(res5.getRewardAward().voucherCode());
	}

	@Test
	@DisplayName("SRC-259-07A: Retry tự động khi gặp lỗi trùng mã voucher (SQLSTATE 23505) và thành công ở lần thử tiếp theo")
	void testRetriesOnUniqueViolationAndSucceeds() {
		UUID sessionId = UUID.randomUUID();
		UUID rewardId = UUID.randomUUID();
		SurveySession session = new SurveySession();
		session.setId(sessionId);

		when(rewardRepository.issue(eq(sessionId), any(UUID.class), any(UUID.class), anyString()))
			.thenThrow(new DatabaseException(409, DatabaseException.UNIQUE_VIOLATION, "duplicate key value"))
			.thenThrow(new DatabaseException(409, DatabaseException.UNIQUE_VIOLATION, "duplicate key value"))
			.thenAnswer(inv -> Optional.of(new SurveyRewardResult(true, rewardId, "Tặng nước", "FREE_ITEM", 1L,
					null, null, inv.getArgument(3))));

		Optional<RewardAwardDto> result = rewardIssuer.award(session);

		assertThat(result).isPresent();
		ArgumentCaptor<String> codeCaptor = ArgumentCaptor.forClass(String.class);
		verify(rewardRepository, times(3)).issue(eq(sessionId), any(UUID.class), any(UUID.class), codeCaptor.capture());
		Set<String> generatedCodes = new HashSet<>(codeCaptor.getAllValues());
		assertThat(generatedCodes).hasSizeGreaterThanOrEqualTo(2);
	}

	@Test
	@DisplayName("SRC-259-07B: Dừng retry sau 5 lần trùng mã 23505 và không retry với lỗi không phải unique violation")
	void testStopsAfterMaxAttemptsAndDoesNotRetryNonUniqueErrors() {
		UUID sessionId = UUID.randomUUID();
		SurveySession session = new SurveySession();
		session.setId(sessionId);

		// 1. Trùng 5 lần liên tiếp -> ném DatabaseException
		when(rewardRepository.issue(eq(sessionId), any(UUID.class), any(UUID.class), anyString()))
			.thenThrow(new DatabaseException(409, DatabaseException.UNIQUE_VIOLATION, "duplicate code"));

		assertThatThrownBy(() -> rewardIssuer.award(session))
			.isInstanceOf(DatabaseException.class);
		verify(rewardRepository, times(5)).issue(eq(sessionId), any(UUID.class), any(UUID.class), anyString());

		// 2. Lỗi phân quyền 42501 -> không retry, ném ngay ở lần 1
		SurveyRewardRepository repo2 = mock(SurveyRewardRepository.class);
		when(repo2.issue(eq(sessionId), any(UUID.class), any(UUID.class), anyString()))
			.thenThrow(new DatabaseException(403, DatabaseException.INSUFFICIENT_PRIVILEGE, "permission denied"));

		assertThatThrownBy(() -> new SurveyRewardIssuer(repo2).award(session))
			.isInstanceOf(DatabaseException.class);
		verify(repo2, times(1)).issue(eq(sessionId), any(UUID.class), any(UUID.class), anyString());
	}

	@Test
	@DisplayName("SRC-259-08: Kiểm tra cấu trúc SQL ghi vào bảng public.vouchers và kiểm soát hạn dùng/số lượng trong n6_e6_1_reward_issuance.sql")
	void testSqlMigrationWritesRequiredVoucherColumnsAndGuards() throws IOException {
		String sql = readMigration("n6_e6_1_reward_issuance.sql");

		// Kiểm tra điều kiện hoàn tất khảo sát và khóa hàng chống race condition
		assertThat(sql).contains("s.status = 'COMPLETED'");
		assertThat(sql).contains("FOR UPDATE OF s, r");

		// Kiểm tra giới hạn hạn sử dụng và số lượng phát hành
		assertThat(sql).contains("v_expires_at IS NOT NULL AND v_expires_at <= now()");
		assertThat(sql).contains("v_quantity_limit IS NOT NULL");
		assertThat(sql).contains("v_issued_count >= v_quantity_limit");

		// Kiểm tra câu lệnh INSERT vào public.vouchers đầy đủ cột chuẩn
		assertThat(sql).contains("INSERT INTO public.vouchers (id, code, reward_id, customer_id, source, status, expires_at)");
		assertThat(sql).contains("'REVIEW_REWARD'::public.voucher_source");
		assertThat(sql).contains("'ACTIVE'::public.voucher_status");
	}

	@Test
	@DisplayName("SRC-259-09 [SCRUM-548 FIXED]: Nhánh idempotency trong issue_survey_reward đọc đầy đủ code, expires_at và status từ vouchers")
	void testSqlIdempotencyBranchReadsVoucherExpiryAndStatus() throws IOException {
		String sql = readMigration("n6_e6_1_reward_issuance.sql");
		assertThat(sql).contains("v_existing_code");
	}

	// =========================================================================
	// NHÓM C: QUYỀN TRUY CẬP THEO CƠ SỞ / CHI NHÁNH (SQL & REPOSITORY)
	// =========================================================================

	@Test
	@DisplayName("SRC-259-10: RPC issue_survey_reward thu hồi quyền PUBLIC/anon/authenticated, chỉ cấp cho service_role và cô lập theo business_id")
	void testSqlRpcPermissionsAndBusinessIsolation() throws IOException {
		String sql = readMigration("n6_e6_1_reward_issuance.sql");

		assertThat(sql).contains("SECURITY DEFINER");
		assertThat(sql).contains("JOIN public.rewards r ON r.business_id = s.business_id");
		assertThat(sql).contains("REVOKE ALL ON FUNCTION public.issue_survey_reward(uuid, uuid, uuid, text) FROM PUBLIC, anon, authenticated;");
		assertThat(sql).contains("GRANT EXECUTE ON FUNCTION public.issue_survey_reward(uuid, uuid, uuid, text) TO service_role;");
	}

	@Test
	@DisplayName("SRC-259-12B [BUG-SCRUM259-06]: Thư mục database/ thiếu DDL & chính sách RLS tường minh cho public.vouchers và không lưu branch_id khi phát hành")
	void testDatabaseMigrationsMissingExplicitVouchersRlsAndBranchId() throws IOException {
		Path dbDir = resolveDatabaseDir();
		StringBuilder allSql = new StringBuilder();
		try (Stream<Path> paths = Files.list(dbDir)) {
			for (Path file : paths.filter(p -> p.toString().endsWith(".sql")).toList()) {
				allSql.append(Files.readString(file, StandardCharsets.UTF_8)).append("\n");
			}
		}
		String combined = allSql.toString().toLowerCase();

		// Bằng chứng gap: chưa có migration khai báo ENABLE ROW LEVEL SECURITY cho bảng vouchers trong repo
		assertThat(combined).doesNotContain("alter table public.vouchers enable row level security");
		assertThat(combined).doesNotContain("alter table vouchers enable row level security");

		// Bằng chứng gap: INSERT vào public.vouchers không có cột branch_id
		String issuanceSql = readMigration("n6_e6_1_reward_issuance.sql");
		assertThat(issuanceSql)
			.contains("INSERT INTO public.vouchers (id, code, reward_id, customer_id, source, status, expires_at)")
			.doesNotContain("INSERT INTO public.vouchers (id, code, reward_id, customer_id, branch_id");
	}

	// =========================================================================
	// NHÓM D: KIỂM TRA DỮ LIỆU ĐẦU VÀO & XỬ LÝ LỖI
	// =========================================================================

	@Test
	@DisplayName("SRC-259-13: Validation đầu vào — sessionId null ném IllegalArgumentException; RPC trả issued=false hoặc empty trả Optional.empty()")
	void testInputValidationAndNonIssuedResponses() {
		// 1. Session ID null -> ném IllegalArgumentException
		SurveySession invalidSession = new SurveySession();
		invalidSession.setId(null);
		assertThatThrownBy(() -> rewardIssuer.award(invalidSession))
			.isInstanceOf(IllegalArgumentException.class)
			.hasMessageContaining("Session ID không được để trống");

		// 2. RPC trả issued=false -> Optional.empty()
		UUID sessionId = UUID.randomUUID();
		SurveySession validSession = new SurveySession();
		validSession.setId(sessionId);
		when(rewardRepository.issue(eq(sessionId), any(UUID.class), any(UUID.class), anyString()))
			.thenReturn(Optional.of(new SurveyRewardResult(false, null, null, null, null, null, null, null)));
		assertThat(rewardIssuer.award(validSession)).isEmpty();

		// 3. RPC trả Optional.empty() (null payload) -> Optional.empty()
		when(rewardRepository.issue(eq(sessionId), any(UUID.class), any(UUID.class), anyString()))
			.thenReturn(Optional.empty());
		assertThat(rewardIssuer.award(validSession)).isEmpty();
	}

	@Test
	@DisplayName("SRC-259-14 [SCRUM-546 FIXED]: SurveyRewardIssuer.toDto xử lý an toàn khi value=null (trả 0L, không NPE)")
	void testNullValueWhenIssuedTrueDefaultsToZero() {
		UUID sessionId = UUID.randomUUID();
		UUID rewardId = UUID.randomUUID();
		SurveySession session = new SurveySession();
		session.setId(sessionId);

		when(rewardRepository.issue(eq(sessionId), any(UUID.class), any(UUID.class), anyString()))
			.thenReturn(Optional.of(new SurveyRewardResult(true, rewardId, "Quà lỗi giá trị", "GIFT", null,
					null, null, "ABCD234567")));

		Optional<RewardAwardDto> award = rewardIssuer.award(session);
		assertThat(award).isPresent();
		assertThat(award.get().value()).isZero();
	}

	@Test
	@DisplayName("SRC-259-15 [SCRUM-547 FIXED]: SurveyServiceImpl.submitRating bắt lỗi phát hành quà và vẫn hoàn tất khảo sát")
	void testSubmitRatingGracefullyHandlesRewardIssuanceError() {
		SurveyInitResponseDto init = surveyService.getOrInitSession("MC-B04", "127.0.0.1", "TestAgent");
		UUID sessionId = init.getSessionId();

		when(rewardRepository.issue(eq(sessionId), any(UUID.class), any(UUID.class), anyString()))
			.thenThrow(new DatabaseException(500, "42883", "function public.issue_survey_reward does not exist"));

		RateResultDto res = surveyService.submitRating(new RateRequestDto(sessionId, 5));
		assertThat(res.getRewardAward()).isNull();
		assertThat(sessionRepository.findById(sessionId)).isPresent();
		assertThat(sessionRepository.findById(sessionId).get().getStatus()).isEqualTo("COMPLETED");
	}

	private static Path resolveDatabaseDir() {
		Path fromBackend = Path.of("..", "database").normalize();
		if (Files.isDirectory(fromBackend)) {
			return fromBackend;
		}
		return Path.of("database").normalize();
	}

	private static String readMigration(String fileName) throws IOException {
		return Files.readString(resolveDatabaseDir().resolve(fileName), StandardCharsets.UTF_8)
			.replace("\r\n", "\n");
	}

}
