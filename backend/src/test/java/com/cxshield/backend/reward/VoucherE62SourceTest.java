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
import com.cxshield.backend.entity.SurveyResponse;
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
import com.cxshield.backend.supabase.SupabaseAdminClient;
import com.cxshield.backend.supabase.SupabaseException;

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
	private SurveyServiceImpl surveyService;
	private Map<UUID, SurveySession> sessionStore;
	private Map<UUID, SurveyResponse> responseStore;

	@BeforeEach
	void setUp() {
		rewardRepository = mock(SurveyRewardRepository.class);
		rewardIssuer = new SurveyRewardIssuer(rewardRepository);

		sessionStore = new ConcurrentHashMap<>();
		responseStore = new ConcurrentHashMap<>();

		QrCode qrCode = new QrCode(QR_ID, BRANCH_ID, "MC-B04", "TABLE", "Bàn 04", "ACTIVE");
		Branch branch = new Branch();
		branch.setId(BRANCH_ID);
		branch.setBusinessId(BUSINESS_ID);
		branch.setName("Chi nhánh Quận 1");
		branch.setAddress("123 Đồng Khởi");
		branch.setHotline("02838221122");
		Business business = new Business();
		business.setId(BUSINESS_ID);
		business.setBrandName("Maison Coffee");
		business.setDisplayName("Maison Coffee & Bistro");
		business.setIndustry("F&B");
		business.setPrimaryColor("#1E3A8A");
		ReviewPlatform platform = new ReviewPlatform(
				PLATFORM_ID, BUSINESS_ID, BRANCH_ID, "Google Maps", "ChIJ1234567890abcdef",
				"https://search.google.com/local/writereview?placeid=ChIJ1234567890abcdef",
				"Maison Coffee & Bistro", "123 Đồng Khởi");

		SupabaseAdminClient supabase = mock(SupabaseAdminClient.class);
		when(supabase.select(eq("qr_codes"), any(), any())).thenAnswer(inv -> {
			Map<String, String> params = inv.getArgument(1);
			return "eq.MC-B04".equals(params.get("code")) ? List.of(qrCode) : List.of();
		});
		when(supabase.select(eq("branches"), any(), any())).thenReturn(List.of(branch));
		when(supabase.select(eq("businesses"), any(), any())).thenReturn(List.of(business));
		when(supabase.select(eq("review_platforms"), any(), any())).thenReturn(List.of(platform));
		when(supabase.select(eq("survey_sessions"), any(), any())).thenAnswer(inv -> {
			Map<String, String> params = inv.getArgument(1);
			String idParam = params.get("id");
			if (idParam != null && idParam.startsWith("eq.")) {
				SurveySession found = sessionStore.get(UUID.fromString(idParam.substring(3)));
				return found != null ? List.of(found) : List.of();
			}
			return List.of();
		});
		doAnswer(inv -> {
			SurveySession s = inv.getArgument(2);
			sessionStore.put(s.getId(), s);
			return null;
		}).when(supabase).upsert(eq("survey_sessions"), eq("id"), any());
		doAnswer(inv -> {
			SurveyResponse r = inv.getArgument(2);
			responseStore.put(r.getId(), r);
			return null;
		}).when(supabase).upsert(eq("survey_responses"), eq("id"), any());

		surveyService = new SurveyServiceImpl(
				new QrCodeRepository(supabase),
				new BranchRepository(supabase),
				new BusinessRepository(supabase),
				new SurveySessionRepository(supabase),
				new SurveyResponseRepository(supabase),
				new ReviewPlatformRepository(supabase),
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
			.thenThrow(new SupabaseException(409, SupabaseException.UNIQUE_VIOLATION, "duplicate key value"))
			.thenThrow(new SupabaseException(409, SupabaseException.UNIQUE_VIOLATION, "duplicate key value"))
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

		// 1. Trùng 5 lần liên tiếp -> ném SupabaseException
		when(rewardRepository.issue(eq(sessionId), any(UUID.class), any(UUID.class), anyString()))
			.thenThrow(new SupabaseException(409, SupabaseException.UNIQUE_VIOLATION, "duplicate code"));

		assertThatThrownBy(() -> rewardIssuer.award(session))
			.isInstanceOf(SupabaseException.class);
		verify(rewardRepository, times(5)).issue(eq(sessionId), any(UUID.class), any(UUID.class), anyString());

		// 2. Lỗi phân quyền 42501 -> không retry, ném ngay ở lần 1
		SurveyRewardRepository repo2 = mock(SurveyRewardRepository.class);
		when(repo2.issue(eq(sessionId), any(UUID.class), any(UUID.class), anyString()))
			.thenThrow(new SupabaseException(403, SupabaseException.INSUFFICIENT_PRIVILEGE, "permission denied"));

		assertThatThrownBy(() -> new SurveyRewardIssuer(repo2).award(session))
			.isInstanceOf(SupabaseException.class);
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
	@DisplayName("SRC-259-09 [BUG-SCRUM259-03]: Nhánh idempotency IF FOUND trong issue_survey_reward chỉ đọc code từ vouchers, trả sai expires_at và bỏ qua status thực tế")
	void testSqlIdempotencyBranchReturnsRewardExpiryInsteadOfVoucherExpiryAndIgnoresStatus() throws IOException {
		String sql = readMigration("n6_e6_1_reward_issuance.sql");

		// Xác nhận bằng chứng lỗi: truy vấn bản ghi vouchers đã tồn tại chỉ SELECT code, không SELECT expires_at hay status
		assertThat(sql).contains("SELECT code\n    INTO v_existing_code\n    FROM public.vouchers\n   WHERE id = p_voucher_id;");
		assertThat(sql).doesNotContain("v_existing_expires_at");
		assertThat(sql).doesNotContain("v_existing_status");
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
	@DisplayName("SRC-259-14 [BUG-SCRUM259-01]: SurveyRewardIssuer.toDto ném NullPointerException khi RPC trả issued=true với value=null")
	void testNullValueWhenIssuedTrueThrowsNullPointerException() {
		UUID sessionId = UUID.randomUUID();
		UUID rewardId = UUID.randomUUID();
		SurveySession session = new SurveySession();
		session.setId(sessionId);

		when(rewardRepository.issue(eq(sessionId), any(UUID.class), any(UUID.class), anyString()))
			.thenReturn(Optional.of(new SurveyRewardResult(true, rewardId, "Quà lỗi giá trị", "GIFT", null,
					null, null, "ABCD234567")));

		// Xác nhận bằng chứng bug: autounboxing Long null -> long trong toDto gây NullPointerException
		assertThatThrownBy(() -> rewardIssuer.award(session))
			.isInstanceOf(NullPointerException.class);
	}

	@Test
	@DisplayName("SRC-259-15 [BUG-SCRUM259-02]: SurveyServiceImpl.submitRating không bắt lỗi từ SurveyRewardIssuer, làm sập API rate dù đã lưu session/response")
	void testSubmitRatingFailsEntireRequestWhenRewardIssuanceThrows() {
		SurveyInitResponseDto init = surveyService.getOrInitSession("MC-B04", "127.0.0.1", "TestAgent");
		UUID sessionId = init.getSessionId();

		when(rewardRepository.issue(eq(sessionId), any(UUID.class), any(UUID.class), anyString()))
			.thenThrow(new SupabaseException(500, "42883", "function public.issue_survey_reward does not exist"));

		// Xác nhận bằng chứng bug: toàn bộ submitRating ném SupabaseException không được catch
		assertThatThrownBy(() -> surveyService.submitRating(new RateRequestDto(sessionId, 5)))
			.isInstanceOf(SupabaseException.class)
			.hasMessageContaining("issue_survey_reward");

		// Trong khi session đã bị đánh dấu COMPLETED và survey_response đã lưu trước đó -> trạng thái bất nhất
		assertThat(sessionStore.get(sessionId).getStatus()).isEqualTo("COMPLETED");
		assertThat(responseStore).hasSize(1);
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
