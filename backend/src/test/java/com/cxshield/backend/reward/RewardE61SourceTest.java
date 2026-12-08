package com.cxshield.backend.reward;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Stream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import com.cxshield.backend.common.ApiException;
import com.cxshield.backend.reward.RewardRepository.RewardRow;
import com.cxshield.backend.reward.dto.RewardDtos.RewardResponse;
import com.cxshield.backend.reward.dto.RewardDtos.SaveRewardRequest;
import com.cxshield.backend.supabase.SupabaseException;

/**
 * SCRUM-309: [E6.1] Kiểm thử mã nguồn cấu hình quà tri ân (Backend & SQL).
 * Story cha: SCRUM-137 (E6.1) | Task code: SCRUM-257.
 */
class RewardE61SourceTest {

	private static final String TOKEN = "owner-jwt";
	private static final UUID BUSINESS_ID = UUID.fromString("a0eebc99-9c0b-4ef8-bb6d-6bb9bd380a11");
	private static final UUID REWARD_ID = UUID.fromString("e61ebc99-9c0b-4ef8-bb6d-6bb9bd380001");

	private RewardRepository repository;
	private RewardService service;

	@BeforeEach
	void setUp() {
		repository = mock(RewardRepository.class);
		service = new RewardService(repository);
		when(repository.findByBusiness(TOKEN, BUSINESS_ID)).thenReturn(List.of());
	}

	@Test
	@DisplayName("TC-09: Cấu hình quà ghi đủ cột vào rewards, trim chuỗi, chuẩn hóa type và migration có unique index uq_rewards_business_id")
	void testCreateAndUpdateNormalizeFieldsAndSqlEnforcesOneRewardPerBusiness() throws IOException {
		OffsetDateTime futureExpiry = OffsetDateTime.parse("2027-12-31T16:59:59Z");
		when(repository.insert(eq(TOKEN), anyMap())).thenAnswer(inv -> Optional.of(row(inv.getArgument(1))));

		RewardResponse created = service.create(TOKEN, BUSINESS_ID,
				new SaveRewardRequest("  Giảm giá đặc biệt  ", " discount_amount ", 50000L, 100, futureExpiry,
						"   ", null));

		assertThat(created.name()).isEqualTo("Giảm giá đặc biệt");
		assertThat(created.type()).isEqualTo("DISCOUNT_AMOUNT");
		assertThat(created.value()).isEqualTo(50000L);
		assertThat(created.conditions()).isNull();
		assertThat(created.pointsCost()).isZero();

		@SuppressWarnings("unchecked")
		ArgumentCaptor<Map<String, Object>> captor = ArgumentCaptor.forClass(Map.class);
		verify(repository).insert(eq(TOKEN), captor.capture());
		assertThat(captor.getValue())
			.containsEntry("business_id", BUSINESS_ID)
			.containsEntry("name", "Giảm giá đặc biệt")
			.containsEntry("type", "DISCOUNT_AMOUNT")
			.containsEntry("value", 50000L)
			.containsEntry("quantity_limit", 100)
			.containsEntry("expires_at", futureExpiry)
			.containsEntry("conditions", null)
			.containsEntry("points_cost", 0);

		String sql = Files.readString(resolveDatabaseDir().resolve("n6_e6_1_reward_issuance.sql"), StandardCharsets.UTF_8);
		assertThat(sql).contains("CREATE UNIQUE INDEX IF NOT EXISTS uq_rewards_business_id");
		assertThat(sql).contains("ON public.rewards (business_id)");
		assertThat(sql).contains("Resolve duplicate rewards per business");
	}

	@Test
	@DisplayName("TC-10: RewardType chấp nhận đủ 4 loại quà hợp lệ, kiểm tra biên giá trị 1..100 cho DISCOUNT_PERCENT và từ chối loại lạ")
	void testRewardTypeParsingAndValueBoundaries() {
		assertThat(RewardType.parse("  discount_percent ")).isEqualTo(RewardType.DISCOUNT_PERCENT);
		assertThat(RewardType.parse("free_item")).isEqualTo(RewardType.FREE_ITEM);
		assertThat(RewardType.parse("GIFT")).isEqualTo(RewardType.GIFT);
		assertThat(RewardType.parse("Discount_Amount")).isEqualTo(RewardType.DISCOUNT_AMOUNT);

		// Biên hợp lệ
		RewardType.DISCOUNT_PERCENT.validateValue(1);
		RewardType.DISCOUNT_PERCENT.validateValue(100);
		RewardType.FREE_ITEM.validateValue(1);
		RewardType.GIFT.validateValue(5);
		RewardType.DISCOUNT_AMOUNT.validateValue(50000);

		// Biên không hợp lệ
		assertThatThrownBy(() -> RewardType.parse("CASHBACK"))
			.isInstanceOfSatisfying(ApiException.class, ex -> {
				assertThat(ex.getCode()).isEqualTo("INVALID_REWARD_TYPE");
				assertThat(ex.getStatus().value()).isEqualTo(422);
			});
		assertThatThrownBy(() -> RewardType.DISCOUNT_PERCENT.validateValue(0))
			.isInstanceOfSatisfying(ApiException.class, ex -> assertThat(ex.getCode()).isEqualTo("INVALID_REWARD_VALUE"));
		assertThatThrownBy(() -> RewardType.DISCOUNT_PERCENT.validateValue(101))
			.isInstanceOfSatisfying(ApiException.class, ex -> assertThat(ex.getCode()).isEqualTo("INVALID_REWARD_VALUE"));
		assertThatThrownBy(() -> RewardType.GIFT.validateValue(-1))
			.isInstanceOfSatisfying(ApiException.class, ex -> assertThat(ex.getCode()).isEqualTo("INVALID_REWARD_VALUE"));
	}

	@Test
	@DisplayName("TC-05 [BUG-SCRUM309-02/04]: Cho phép lưu expiresAt trong quá khứ (năm 2020) và RewardType.parse(null) ném NullPointerException")
	void testPastExpiryAcceptedAndNullRewardTypeThrowsNpe() {
		OffsetDateTime pastExpiry = OffsetDateTime.parse("2020-01-01T00:00:00Z");
		when(repository.insert(eq(TOKEN), anyMap())).thenAnswer(inv -> Optional.of(row(inv.getArgument(1))));

		// Bằng chứng BUG-SCRUM309-02: Backend chấp nhận expiresAt trong quá khứ không báo lỗi
		RewardResponse created = service.create(TOKEN, BUSINESS_ID,
				new SaveRewardRequest("Quà quá hạn", "FREE_ITEM", 1L, 10, pastExpiry, null, 0));
		assertThat(created.expiresAt()).isEqualTo(pastExpiry);

		// Bằng chứng BUG-SCRUM309-04: RewardType.parse(null) ném NullPointerException thay vì ApiException
		assertThatThrownBy(() -> RewardType.parse(null))
			.isInstanceOf(NullPointerException.class);
	}

	@Test
	@DisplayName("TC-06 [BUG-SCRUM309-04]: Xử lý mã lỗi 409 khi trùng unique index 23505, 403 khi insert bị RLS chặn, nhưng update bị chặn lại trả 404")
	void testCreateConflictForbiddenAndUpdateMasksForbiddenAsNotFound() {
		// 1. Race condition unique violation 23505 -> 409 REWARD_ALREADY_CONFIGURED
		when(repository.insert(eq(TOKEN), anyMap()))
			.thenThrow(new SupabaseException(409, SupabaseException.UNIQUE_VIOLATION, "duplicate uq_rewards_business_id"));

		assertThatThrownBy(() -> service.create(TOKEN, BUSINESS_ID,
				new SaveRewardRequest("Voucher", "FREE_ITEM", 1L, null, null, null, null)))
			.isInstanceOfSatisfying(ApiException.class, ex -> {
				assertThat(ex.getCode()).isEqualTo("REWARD_ALREADY_CONFIGURED");
				assertThat(ex.getStatus().value()).isEqualTo(409);
			});

		// 2. Insert trả Optional.empty() (RLS chặn) -> 403 FORBIDDEN
		when(repository.insert(eq(TOKEN), anyMap())).thenReturn(Optional.empty());
		assertThatThrownBy(() -> service.create(TOKEN, BUSINESS_ID,
				new SaveRewardRequest("Voucher", "FREE_ITEM", 1L, null, null, null, null)))
			.isInstanceOfSatisfying(ApiException.class, ex -> {
				assertThat(ex.getCode()).isEqualTo("FORBIDDEN");
				assertThat(ex.getStatus().value()).isEqualTo(403);
			});

		// 3. Update trả Optional.empty() (kể cả do thiếu quyền RLS) -> trả cứng 404 REWARD_NOT_FOUND
		when(repository.update(eq(TOKEN), eq(BUSINESS_ID), eq(REWARD_ID), anyMap())).thenReturn(Optional.empty());
		assertThatThrownBy(() -> service.update(TOKEN, BUSINESS_ID, REWARD_ID,
				new SaveRewardRequest("Voucher", "FREE_ITEM", 1L, null, null, null, null)))
			.isInstanceOfSatisfying(ApiException.class, ex -> {
				assertThat(ex.getCode()).isEqualTo("REWARD_NOT_FOUND");
				assertThat(ex.getStatus().value()).isEqualTo(404);
			});
	}

	@Test
	@DisplayName("TC-03B [BUG-SCRUM309-03]: Thư mục database/ chưa có migration bật RLS và policy phân quyền tường minh cho public.rewards")
	void testDatabaseMigrationsMissingExplicitRewardsRls() throws IOException {
		Path dbDir = resolveDatabaseDir();
		StringBuilder allSql = new StringBuilder();
		try (Stream<Path> paths = Files.list(dbDir)) {
			for (Path file : paths.filter(p -> p.toString().endsWith(".sql")).toList()) {
				allSql.append(Files.readString(file, StandardCharsets.UTF_8)).append("\n");
			}
		}
		String combined = allSql.toString().toLowerCase();

		assertThat(combined).doesNotContain("alter table public.rewards enable row level security");
		assertThat(combined).doesNotContain("alter table rewards enable row level security");
	}

	private static Path resolveDatabaseDir() {
		Path fromBackend = Path.of("..", "database").normalize();
		return Files.isDirectory(fromBackend) ? fromBackend : Path.of("database").normalize();
	}

	private static RewardRow row(Map<String, Object> values) {
		return new RewardRow(REWARD_ID, (UUID) values.get("business_id"), (String) values.get("name"),
				(String) values.get("type"), ((Number) values.get("value")).longValue(),
				(Integer) values.get("quantity_limit"), (OffsetDateTime) values.get("expires_at"),
				(String) values.get("conditions"), (Integer) values.get("points_cost"), null, null);
	}

}
