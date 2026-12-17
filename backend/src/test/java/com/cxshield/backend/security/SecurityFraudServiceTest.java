package com.cxshield.backend.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import jakarta.validation.Validation;
import jakarta.validation.Validator;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import com.cxshield.backend.account.AccountRepository;
import com.cxshield.backend.account.AccountRepository.MembershipRow;
import com.cxshield.backend.account.AccountRepository.RoleRef;
import com.cxshield.backend.common.ApiException;
import com.cxshield.backend.db.Db;
import com.cxshield.backend.security.SecurityFraudDtos.BlockIpRequest;
import com.cxshield.backend.security.SecurityFraudRepository.BlockedIpRow;

/** SCRUM-615: validate IPv4/IPv6, scope businessId trong isBlocked, bảo vệ IP toàn cục khi gỡ chặn. */
class SecurityFraudServiceTest {

	private static final Instant NOW = Instant.parse("2026-12-15T00:00:00Z");
	private static final String IP = "203.0.113.9";

	private final UUID businessA = UUID.randomUUID();
	private final UUID businessB = UUID.randomUUID();
	private final UUID userId = UUID.randomUUID();

	private AccountRepository accountRepository;
	private SecurityFraudRepository repository;
	private SecurityFraudService service;

	@BeforeEach
	void setUp() {
		accountRepository = mock(AccountRepository.class);
		repository = mock(SecurityFraudRepository.class);
		when(repository.isEnabled()).thenReturn(true);
		when(accountRepository.findActiveMemberships(anyString(), eq(userId)))
				.thenReturn(List.of(new MembershipRow(UUID.randomUUID(), businessA, "ACTIVE",
						new RoleRef("OWNER"), null)));
		service = new SecurityFraudService(accountRepository, repository, Clock.fixed(NOW, ZoneOffset.UTC));
	}

	private static BlockedIpRow block(UUID businessId, String ip) {
		return new BlockedIpRow(UUID.randomUUID(), businessId, ip, "spam", null,
				OffsetDateTime.ofInstant(NOW, ZoneOffset.UTC));
	}

	@Test
	void isBlockedMatchesOnlyOwnBusinessOrGlobalRows() {
		when(repository.findActiveBlocks()).thenReturn(List.of(
				block(businessA, IP), block(null, "198.51.100.7")));

		// Chặn ở cơ sở A: chặn ở A, không chặn ở B, không chặn khi chưa rõ cơ sở.
		assertThat(service.isBlocked(IP, businessA)).isTrue();
		assertThat(service.isBlocked(IP, businessB)).isFalse();
		assertThat(service.isBlocked(IP, null)).isFalse();

		// Chặn toàn cục: chặn ở mọi cơ sở và cả khi chưa rõ cơ sở.
		assertThat(service.isBlocked("198.51.100.7", businessA)).isTrue();
		assertThat(service.isBlocked("198.51.100.7", businessB)).isTrue();
		assertThat(service.isBlocked("198.51.100.7", null)).isTrue();
	}

	@Test
	void blockIpRejectsInvalidIpWithoutWritingToDatabase() {
		for (String invalid : List.of("not-an-ip-abc", "999.1.1.1", "example.com", "1.2.3",
				"1.2.3.4.5", "01.2.3.4", "1.2.3.-1", "::ffff:999.1.1.1", "gggg::1", "1:2:3:4:5:6:7:8:9")) {
			assertThatThrownBy(() -> service.blockIp("token", userId, businessA,
					new BlockIpRequest(invalid, "spam", null)))
					.as(invalid)
					.isInstanceOfSatisfying(ApiException.class, ex -> {
						assertThat(ex.getStatus().value()).isEqualTo(400);
						assertThat(ex.getCode()).isEqualTo("INVALID_IP_ADDRESS");
					});
		}
		verify(repository, never()).insertBlock(any());
	}

	@Test
	void blockIpRejectsBlankIp() {
		assertThatThrownBy(() -> service.blockIp("token", userId, businessA,
				new BlockIpRequest("  ", "spam", null)))
				.isInstanceOfSatisfying(ApiException.class, ex ->
						assertThat(ex.getStatus().value()).isEqualTo(400));
		verify(repository, never()).insertBlock(any());
	}

	@Test
	void blockIpAcceptsValidIpv4AndIpv6() {
		when(repository.insertBlock(any())).thenAnswer(invocation -> {
			@SuppressWarnings("unchecked")
			Map<String, Object> values = invocation.getArgument(0);
			return new BlockedIpRow(UUID.randomUUID(), businessA, (String) values.get("ip_address"),
					(String) values.get("reason"), null, OffsetDateTime.ofInstant(NOW, ZoneOffset.UTC));
		});

		assertThat(service.blockIp("token", userId, businessA,
				new BlockIpRequest("203.0.113.9", "spam", null)).ipAddress()).isEqualTo("203.0.113.9");
		assertThat(service.blockIp("token", userId, businessA,
				new BlockIpRequest("2001:db8::1", "spam", null)).ipAddress()).isEqualTo("2001:db8::1");
		assertThat(service.blockIp("token", userId, businessA,
				new BlockIpRequest("::ffff:192.0.2.1", null, 24)).ipAddress()).isEqualTo("::ffff:192.0.2.1");
	}

	@Test
	void blockIpRequestBeanValidationRejectsGarbageIp() {
		Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

		assertThat(validator.validate(new BlockIpRequest("not-an-ip-abc", null, null)))
				.anyMatch(violation -> violation.getPropertyPath().toString().equals("ipAddress"));
		assertThat(validator.validate(new BlockIpRequest("203.0.113.9", null, null))).isEmpty();
		assertThat(validator.validate(new BlockIpRequest("2001:db8::1", null, null))).isEmpty();
	}

	@Test
	void unblockIpReturns404WhenBlockIsGlobalOrOwnedByAnotherBusiness() {
		UUID globalBlockId = UUID.randomUUID();
		when(repository.deleteBlock(globalBlockId, businessA)).thenReturn(false);

		assertThatThrownBy(() -> service.unblockIp("token", userId, businessA, globalBlockId))
				.isInstanceOfSatisfying(ApiException.class, ex -> {
					assertThat(ex.getStatus().value()).isEqualTo(404);
					assertThat(ex.getCode()).isEqualTo("BLOCKED_IP_NOT_FOUND");
				});
	}

	@Test
	void unblockIpDeletesOwnBusinessBlock() {
		UUID ownBlockId = UUID.randomUUID();
		when(repository.deleteBlock(ownBlockId, businessA)).thenReturn(true);

		service.unblockIp("token", userId, businessA, ownBlockId);

		verify(repository).deleteBlock(ownBlockId, businessA);
	}

	@Test
	void repositoryDeleteBlockSqlNeverMatchesGlobalRows() {
		Db db = mock(Db.class);
		when(db.isEnabled()).thenReturn(true);
		when(db.service()).thenReturn(Db.Session.SERVICE);
		SecurityFraudRepository realRepository = new SecurityFraudRepository(db);
		UUID blockId = UUID.randomUUID();

		boolean deleted = realRepository.deleteBlock(blockId, businessA);

		assertThat(deleted).isFalse(); // db.update của mock trả 0 dòng bị ảnh hưởng
		ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
		verify(db).update(eq(Db.Session.SERVICE), sql.capture(), eq(blockId), eq(businessA));
		assertThat(sql.getValue())
				.contains("business_id = ?")
				.doesNotContain("business_id is null")
				.doesNotContain("is not distinct from");
	}

}
