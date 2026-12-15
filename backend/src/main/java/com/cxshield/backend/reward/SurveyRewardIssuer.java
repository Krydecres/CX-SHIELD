package com.cxshield.backend.reward;

import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Service;

import com.cxshield.backend.entity.SurveySession;
import com.cxshield.backend.reward.SurveyRewardRepository.SurveyRewardResult;
import com.cxshield.backend.reward.dto.RewardAwardDto;
import com.cxshield.backend.db.DatabaseException;

@Service
public class SurveyRewardIssuer {

	private static final char[] CODE_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789".toCharArray();
	private static final int CODE_LENGTH = 10;
	private static final int MAX_CODE_ATTEMPTS = 5;
	private static final SecureRandom RANDOM = new SecureRandom();

	private final SurveyRewardRepository repository;

	public SurveyRewardIssuer(SurveyRewardRepository repository) {
		this.repository = repository;
	}

	public Optional<RewardAwardDto> award(SurveySession session) {
		if (session.getId() == null) {
			throw new IllegalArgumentException("Session ID không được để trống");
		}

		UUID customerId = UUID.randomUUID();
		UUID voucherId = stableId("voucher", session.getId());
		for (int attempt = 0; attempt < MAX_CODE_ATTEMPTS; attempt++) {
			try {
				Optional<SurveyRewardResult> result = repository.issue(session.getId(), customerId, voucherId, newCode());
				return result.filter(SurveyRewardResult::issued).map(SurveyRewardIssuer::toDto);
			}
			catch (DatabaseException ex) {
				if (!ex.isUniqueViolation() || attempt == MAX_CODE_ATTEMPTS - 1) {
					throw ex;
				}
			}
		}
		throw new IllegalStateException("Không thể tạo mã quà tri ân duy nhất.");
	}

	private static UUID stableId(String kind, UUID sessionId) {
		return UUID.nameUUIDFromBytes(("cxshield-survey-" + kind + ":" + sessionId).getBytes(StandardCharsets.UTF_8));
	}

	private static String newCode() {
		StringBuilder code = new StringBuilder(CODE_LENGTH);
		for (int i = 0; i < CODE_LENGTH; i++) {
			code.append(CODE_ALPHABET[RANDOM.nextInt(CODE_ALPHABET.length)]);
		}
		return code.toString();
	}

	private static RewardAwardDto toDto(SurveyRewardResult result) {
		// SCRUM-546: value có thể null khi reward cấu hình thiếu — mặc định 0 thay vì unbox gây NPE.
		long value = result.value() == null ? 0L : result.value();
		return new RewardAwardDto(result.rewardId(), result.name(), result.type(), value, result.conditions(),
				result.expiresAt(), result.voucherCode());
	}

}
