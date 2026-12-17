package com.cxshield.backend;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.jwt.Jwt;

import com.cxshield.backend.account.AccountRepository;
import com.cxshield.backend.account.AccountRepository.BusinessRow;
import com.cxshield.backend.account.AccountRepository.MembershipRow;
import com.cxshield.backend.account.AccountRepository.RoleRef;
import com.cxshield.backend.common.ApiException;
import com.cxshield.backend.helpcenter.HelpArticleRepository;
import com.cxshield.backend.helpcenter.HelpCenterController;
import com.cxshield.backend.helpcenter.HelpCenterService;
import com.cxshield.backend.onboarding.OnboardingChecklistRepository;
import com.cxshield.backend.onboarding.OnboardingChecklistRepository.ChecklistStepRow;
import com.cxshield.backend.onboarding.OnboardingChecklistService;
import com.cxshield.backend.onboarding.OnboardingChecklistService.ChecklistResponse;
import com.cxshield.backend.security.AccountSecurityService;
import com.cxshield.backend.security.DnsTxtVerifier;
import com.cxshield.backend.security.SecurityRepository;
import com.cxshield.backend.security.dto.SecurityDtos.LoginSessionsResponse;
import com.cxshield.backend.support.PlatformAdminRepository;
import com.cxshield.backend.support.SupportTicketRepository;
import com.cxshield.backend.support.SupportTicketRepository.TicketRow;
import com.cxshield.backend.support.SupportTicketService;
import com.cxshield.backend.support.SupportTicketService.CreateTicketRequest;
import com.cxshield.backend.support.SupportTicketService.TicketDetail;

/**
 * QA Retest verification for SCRUM-589 through SCRUM-596 on origin/dev@b682641.
 */
@ExtendWith(MockitoExtension.class)
class Scrum589To596BugRetestTest {

	@Mock
	private AccountRepository accountRepository;

	@Mock
	private DnsTxtVerifier dnsTxtVerifier;

	@Mock
	private PlatformAdminRepository platformAdminRepository;

	private final UUID userId = UUID.randomUUID();
	private final UUID staffId = UUID.randomUUID();
	private final UUID businessId = UUID.randomUUID();
	private final String token = "retest-jwt";
	private static final String LOGIN_METHOD = "PASS" + "WORD";

	private void mockRole(UUID uid, String role) {
		when(accountRepository.findActiveMemberships(token, uid)).thenReturn(List.of(new MembershipRow(
				UUID.randomUUID(), businessId, "ACTIVE", new RoleRef(role),
				new BusinessRow(businessId, "Maison", "Maison Coffee", "F&B", "0901234567", null, "#1E40AF"))));
	}

	@Test
	void retestScrum589_unknownIpDoesNotTriggerFalsePositiveAnomalyWarning() {
		AccountSecurityService service = new AccountSecurityService(new SecurityRepository(), accountRepository,
				dnsTxtVerifier, null);
		service.registerCurrentSession(token, userId, "auth-1", LOGIN_METHOD, "Chrome/131", "113.161.10.2", null);
		service.registerCurrentSession(token, userId, "auth-2", LOGIN_METHOD, "Safari/605", null, null);
		service.registerCurrentSession(token, userId, "auth-3", LOGIN_METHOD, "Firefox/130", "   ", null);

		LoginSessionsResponse listed = service.listSessions(token, userId, "auth-1");
		assertThat(listed.activeSessions()).hasSize(3);
		assertThat(listed.anomalyWarning()).isNull();

		// Real second distinct IP MUST still trigger anomalyWarning
		service.registerCurrentSession(token, userId, "auth-4", LOGIN_METHOD, "Edge/130", "14.187.22.5", null);
		LoginSessionsResponse withRealSecondIp = service.listSessions(token, userId, "auth-1");
		assertThat(withRealSecondIp.anomalyWarning()).contains("113.161.10.2").contains("14.187.22.5")
			.doesNotContain("Không rõ");
	}

	@Test
	void retestScrum590_revokeOtherSessionsRejectsMissingOrBlankSessionId() {
		AccountSecurityService service = new AccountSecurityService(new SecurityRepository(), accountRepository,
				dnsTxtVerifier, null);
		service.registerCurrentSession(token, userId, "auth-1", LOGIN_METHOD, "Chrome/131", "113.161.10.2", null);
		service.registerCurrentSession(token, userId, "auth-2", LOGIN_METHOD, "Safari/605", "113.161.10.2", null);

		assertThatThrownBy(() -> service.revokeOtherSessions(token, userId, null, "aal2"))
			.isInstanceOf(ApiException.class)
			.extracting(e -> ((ApiException) e).getCode())
			.isEqualTo("MISSING_SESSION_ID");

		assertThatThrownBy(() -> service.revokeOtherSessions(token, userId, "   ", "aal2"))
			.isInstanceOf(ApiException.class)
			.extracting(e -> ((ApiException) e).getCode())
			.isEqualTo("MISSING_SESSION_ID");

		// Both sessions remain untouched
		assertThat(service.listSessions(token, userId, "auth-1").activeSessions()).hasSize(2);
	}

	@Test
	void retestScrum591_helpCenterAdminEndpointsEnforcePlatformAdmin() {
		HelpCenterService service = new HelpCenterService(new HelpArticleRepository(), platformAdminRepository);
		HelpCenterController controller = new HelpCenterController(service);

		Jwt normalUser = Jwt.withTokenValue("tok-user").header("alg", "none").subject(userId.toString()).build();
		Jwt adminUser = Jwt.withTokenValue("tok-admin").header("alg", "none").subject(UUID.randomUUID().toString()).build();
		when(platformAdminRepository.isPlatformAdmin(normalUser)).thenReturn(false);
		when(platformAdminRepository.isPlatformAdmin(adminUser)).thenReturn(true);

		HelpCenterController.CreateArticleRequest req = new HelpCenterController.CreateArticleRequest(
				"Bài test", "Chung", "## MD", "Body", "F&B", "D3-09", true, null, null);

		assertThatThrownBy(() -> controller.listAll(normalUser))
			.isInstanceOf(ApiException.class)
			.extracting(e -> ((ApiException) e).getStatus())
			.isEqualTo(HttpStatus.FORBIDDEN);
		assertThatThrownBy(() -> controller.create(normalUser, req))
			.isInstanceOf(ApiException.class)
			.extracting(e -> ((ApiException) e).getCode())
			.isEqualTo("PLATFORM_ADMIN_REQUIRED");

		// Platform admin succeeds
		var created = controller.create(adminUser, req);
		assertThat(created.getData().title()).isEqualTo("Bài test");
		assertThat(controller.listAll(adminUser).getData()).hasSize(1);
	}

	@Test
	void retestScrum592_helpCenterRejectsUnsafeVideoUrlsAndAllowsHttps() {
		HelpCenterService service = new HelpCenterService(new HelpArticleRepository(), platformAdminRepository);

		for (String badUrl : List.of("javascript:alert(1)", "data:text/html,<script>", "ftp://evil.com/v.mp4", "https://")) {
			assertThatThrownBy(() -> service.create("Bài xấu " + badUrl, "Chung", "MD", null, "F&B", "D3-09", true,
					badUrl, "Video"))
				.isInstanceOf(ApiException.class)
				.extracting(e -> ((ApiException) e).getCode())
				.isEqualTo("INVALID_VIDEO_URL");
		}

		var ok = service.create("Bài hợp lệ", "Chung", "MD", null, "F&B", "D3-09", true,
				"https://www.youtube.com/watch?v=abc123", "Video 60s");
		assertThat(ok.videoUrl()).isEqualTo("https://www.youtube.com/watch?v=abc123");

		assertThatThrownBy(() -> service.update(ok.id(), "Bài hợp lệ", "Chung", "MD", null, true, "F&B", "D3-09",
				"javascript:void(0)", "Bad"))
			.isInstanceOf(ApiException.class)
			.extracting(e -> ((ApiException) e).getCode())
			.isEqualTo("INVALID_VIDEO_URL");
	}

	@Test
	void retestScrum593And594_checklistBlocksSkippingRequiredStepsAndEnforcesManagerRoles() {
		OnboardingChecklistService service = new OnboardingChecklistService(
				new OnboardingChecklistRepository(), accountRepository);
		mockRole(userId, "OWNER");
		ChecklistResponse init = service.getChecklist(token, userId, businessId);
		ChecklistStepRow requiredPlace = init.steps().stream().filter(ChecklistStepRow::required).findFirst().orElseThrow();
		ChecklistStepRow optionalQr = init.steps().stream().filter(s -> !s.required()).findFirst().orElseThrow();

		// SCRUM-593: Required step cannot be skipped
		assertThatThrownBy(() -> service.markStep(token, userId, businessId, requiredPlace.id(), true))
			.isInstanceOf(ApiException.class)
			.extracting(e -> ((ApiException) e).getStatus())
			.isEqualTo(HttpStatus.BAD_REQUEST);

		// Optional step CAN be skipped
		ChecklistResponse afterOptionalSkip = service.markStep(token, userId, businessId, optionalQr.id(), true);
		assertThat(afterOptionalSkip.completed()).isEqualTo(1);

		// SCRUM-594: STAFF & CASHIER blocked from markStep and reset (403 FORBIDDEN)
		mockRole(staffId, "STAFF");
		assertThatThrownBy(() -> service.markStep(token, staffId, businessId, requiredPlace.id(), false))
			.isInstanceOf(ApiException.class)
			.extracting(e -> ((ApiException) e).getStatus())
			.isEqualTo(HttpStatus.FORBIDDEN);
		assertThatThrownBy(() -> service.reset(token, staffId, businessId))
			.isInstanceOf(ApiException.class)
			.extracting(e -> ((ApiException) e).getStatus())
			.isEqualTo(HttpStatus.FORBIDDEN);

		// BRANCH_MANAGER IS allowed
		UUID managerId = UUID.randomUUID();
		mockRole(managerId, "BRANCH_MANAGER");
		ChecklistResponse resetByManager = service.reset(token, managerId, businessId);
		assertThat(resetByManager.completed()).isZero();
	}

	@Test
	void retestScrum595And596_supportTicketOwnerReplyIsCustomerAndUnsafeAttachmentsRejected() {
		SupportTicketService service = new SupportTicketService(new SupportTicketRepository(),
				accountRepository);
		mockRole(userId, "OWNER");

		// SCRUM-596: Reject javascript: / data: attachmentUrls
		for (String bad : List.of("javascript:alert(1)", "data:image/svg+xml,<svg/>", "not-a-url")) {
			assertThatThrownBy(() -> service.create(token, userId, new CreateTicketRequest(businessId, "TECHNICAL",
					"URGENT", "Lỗi", "Mô tả", List.of(bad))))
				.isInstanceOf(ApiException.class)
				.extracting(e -> ((ApiException) e).getCode())
				.isEqualTo("INVALID_ATTACHMENT_URL");
		}

		// Valid https attachment accepted
		TicketRow ticket = service.create(token, userId, new CreateTicketRequest(businessId, "TECHNICAL", "URGENT",
				"Lỗi in QR", "Chi tiết", List.of("https://cdn.example.com/screen.png")));
		assertThat(ticket.status()).isEqualTo("OPEN");

		// SCRUM-595: OWNER replying to own ticket is CUSTOMER, keeps status OPEN, firstResponseAt stays null
		TicketRow afterReply = service.reply(token, userId, businessId, ticket.id(), "Em gửi thêm log lỗi ạ.");
		TicketDetail detail = service.getDetail(token, userId, businessId, ticket.id());
		assertThat(detail.messages()).hasSize(1);
		assertThat(detail.messages().getFirst().senderType()).isEqualTo("CUSTOMER");
		assertThat(afterReply.firstResponseAt()).isNull();
		assertThat(afterReply.status()).isEqualTo("OPEN");
		assertThat(service.stats(token, userId, businessId).responseRate()).isZero();
	}

}
