package com.cxshield.backend.security;

import java.time.Clock;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import com.cxshield.backend.security.SecurityRepository.UserSecurityRow;
import com.cxshield.backend.security.dto.SecurityDtos.PasswordPolicyResponse;

/**
 * D6-01 — chính sách đổi mật khẩu định kỳ.
 *
 * <p>
 * Mốc tính là {@code users.password_changed_at}; tài khoản chưa từng đổi mật khẩu dùng
 * {@code users.created_at}. Sau khi frontend đổi mật khẩu thành công (Supabase Auth), nó gọi
 * {@code POST /security/password-changed} để backend ghi lại mốc mới.
 * </p>
 */
@Service
public class PasswordPolicyService {

	private final SecurityRepository repository;
	private final Clock clock;
	private final int maxAgeDays;
	private final int warningDays;

	@Autowired
	public PasswordPolicyService(SecurityRepository repository,
			@Value("${cxshield.security.password-max-age-days:90}") int maxAgeDays,
			@Value("${cxshield.security.password-warning-days:14}") int warningDays) {
		this(repository, maxAgeDays, warningDays, Clock.systemUTC());
	}

	PasswordPolicyService(SecurityRepository repository, int maxAgeDays, int warningDays, Clock clock) {
		this.repository = repository;
		this.maxAgeDays = Math.max(1, maxAgeDays);
		this.warningDays = Math.max(0, warningDays);
		this.clock = clock;
	}

	public PasswordPolicyResponse getPolicy(String token, UUID userId) {
		UserSecurityRow row = repository.findUserSecurity(token, userId).orElse(null);
		if (row == null) {
			// Chưa có dữ liệu chính sách (hoặc chưa migrate): không chặn người dùng.
			return new PasswordPolicyResponse(null, null, maxAgeDays, false, false, maxAgeDays);
		}
		OffsetDateTime now = OffsetDateTime.now(clock);
		OffsetDateTime anchor = row.passwordChangedAt() != null ? row.passwordChangedAt() : row.createdAt();
		if (anchor == null) {
			// Không có mốc nào: coi như vừa đổi để không chặn oan tài khoản cũ.
			anchor = now;
		}
		OffsetDateTime expiresAt = anchor.plusDays(maxAgeDays);
		boolean expired = !now.isBefore(expiresAt);
		int daysRemaining = expired ? 0
				: (int) Math.max(0, Math.ceil(Duration.between(now, expiresAt).toMinutes() / 1440.0));
		boolean warning = !expired && daysRemaining <= warningDays;
		return new PasswordPolicyResponse(anchor, expiresAt, daysRemaining, expired, warning, maxAgeDays);
	}

	public PasswordPolicyResponse markChanged(UUID userId) {
		OffsetDateTime now = OffsetDateTime.now(clock);
		repository.markPasswordChanged(userId, now);
		OffsetDateTime expiresAt = now.plusDays(maxAgeDays);
		return new PasswordPolicyResponse(now, expiresAt, maxAgeDays, false, false, maxAgeDays);
	}

}
