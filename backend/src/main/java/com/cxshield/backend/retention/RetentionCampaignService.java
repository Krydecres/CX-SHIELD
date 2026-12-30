package com.cxshield.backend.retention;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.stream.Collectors;

import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import com.cxshield.backend.account.AccountRepository;
import com.cxshield.backend.account.AccountRepository.BranchRow;
import com.cxshield.backend.account.AccountRepository.MembershipRow;
import com.cxshield.backend.common.ApiException;
import com.cxshield.backend.retention.RetentionCampaignDtos.EligibleCustomerPreviewDto;
import com.cxshield.backend.retention.RetentionCampaignDtos.ExecuteCampaignResponse;
import com.cxshield.backend.retention.RetentionCampaignDtos.RetentionCampaignDto;
import com.cxshield.backend.retention.RetentionCampaignDtos.RetentionCampaignListResponse;
import com.cxshield.backend.retention.RetentionCampaignDtos.UpsertRetentionCampaignRequest;
import com.cxshield.backend.retention.RetentionCampaignRepository.CampaignRow;
import com.cxshield.backend.retention.RetentionCampaignRepository.CustomerCandidateRow;
import com.cxshield.backend.retention.RetentionCampaignRepository.DeliveryStats;
import com.cxshield.backend.retention.RetentionCampaignRepository.EnabledCampaignRow;
import com.cxshield.backend.retention.RetentionCampaignRepository.RewardRow;

/**
 * SCRUM-304 (E9.3 / D4-10): Nghiệp vụ kịch bản chăm sóc khách hàng cũ tự động qua Zalo OA / SMS
 * và xuất file Excel (.xlsx) dữ liệu chiến dịch & khách hàng đủ điều kiện.
 */
@Service
public class RetentionCampaignService {

	private static final Set<String> VALID_TRIGGERS = Set.of(
			RetentionCampaignDtos.TRIGGER_BIRTHDAY,
			RetentionCampaignDtos.TRIGGER_INACTIVE_30_DAYS,
			RetentionCampaignDtos.TRIGGER_VOUCHER_EXPIRING_3_DAYS);

	private static final Set<String> VALID_CHANNELS = Set.of(
			RetentionCampaignDtos.CHANNEL_ZALO_OA,
			RetentionCampaignDtos.CHANNEL_SMS);

	private static final Logger log = LoggerFactory.getLogger(RetentionCampaignService.class);

	/** Hạn dùng của mã cấp kèm tin chăm sóc. */
	private static final int VOUCHER_DAYS = 30;

	private static final Set<String> MANAGER_ROLES = Set.of("OWNER", "BRANCH_MANAGER");
	private static final ZoneId VN_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
	private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("dd/MM/yyyy").withZone(VN_ZONE);
	private static final DateTimeFormatter DATETIME_FMT = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm").withZone(VN_ZONE);

	private final AccountRepository accountRepository;
	private final RetentionCampaignRepository campaignRepository;

	public RetentionCampaignService(AccountRepository accountRepository,
			RetentionCampaignRepository campaignRepository) {
		this.accountRepository = accountRepository;
		this.campaignRepository = campaignRepository;
	}

	public RetentionCampaignListResponse list(String token, UUID userId, UUID businessId, UUID branchId) {
		MembershipRow membership = requireMembership(token, userId, businessId);
		if (branchId != null) {
			verifyBranchAccess(token, businessId, branchId);
		}
		List<CampaignRow> rows = campaignRepository.findByBusiness(businessId, branchId);
		if (branchId == null && !isBusinessWideRole(membership.roleName())) {
			Set<UUID> allowed = allowedBranchIds(token, businessId);
			rows = rows.stream()
					.filter(c -> c.branchId() == null || allowed.contains(c.branchId()))
					.toList();
		}
		Map<UUID, DeliveryStats> stats = campaignRepository.findDeliveryStats(businessId);
		List<RetentionCampaignDto> items = rows.stream()
				.map(row -> toDto(row, stats.get(row.id())))
				.toList();
		int activeCount = (int) items.stream().filter(RetentionCampaignDto::enabled).count();
		int totalSent = items.stream().mapToInt(RetentionCampaignDto::totalSentCount).sum();
		return new RetentionCampaignListResponse(items, activeCount, totalSent, canManage(membership));
	}

	public RetentionCampaignDto create(String token, UUID userId, UUID businessId,
			UpsertRetentionCampaignRequest request) {
		MembershipRow membership = requireManager(token, userId, businessId);
		ValidatedInput input = validateRequest(request);
		UUID effectiveBranchId = resolveBranchForMutation(token, membership, businessId, input.branchId());
		CampaignRow saved = campaignRepository.insert(new CampaignRow(
				null,
				businessId,
				effectiveBranchId,
				input.name(),
				input.triggerType(),
				input.triggerDays(),
				input.channel(),
				input.messageTemplate(),
				input.rewardId(),
				input.rewardLabel(),
				input.enabled(),
				null,
				0,
				0,
				userId,
				null,
				null));
		return toDto(saved, null);
	}

	public RetentionCampaignDto update(String token, UUID userId, UUID businessId, UUID campaignId,
			UpsertRetentionCampaignRequest request) {
		MembershipRow membership = requireManager(token, userId, businessId);
		CampaignRow existing = campaignRepository.findById(businessId, campaignId)
				.orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "CAMPAIGN_NOT_FOUND",
						"Không tìm thấy kịch bản chăm sóc khách hàng."));
		verifyCampaignBranchAccess(token, membership, businessId, existing.branchId(), true);
		ValidatedInput input = validateRequest(request);
		UUID effectiveBranchId = resolveBranchForMutation(token, membership, businessId, input.branchId());
		CampaignRow updated = campaignRepository.update(new CampaignRow(
				existing.id(),
				businessId,
				effectiveBranchId,
				input.name(),
				input.triggerType(),
				input.triggerDays(),
				input.channel(),
				input.messageTemplate(),
				input.rewardId(),
				input.rewardLabel(),
				input.enabled(),
				existing.lastRunAt(),
				existing.lastSentCount(),
				existing.totalSentCount(),
				existing.createdBy(),
				existing.createdAt(),
				Instant.now()))
				.orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "CAMPAIGN_NOT_FOUND",
						"Không tìm thấy kịch bản chăm sóc khách hàng."));
		return toDto(updated, campaignRepository.findDeliveryStats(businessId).get(updated.id()));
	}

	public void delete(String token, UUID userId, UUID businessId, UUID campaignId) {
		MembershipRow membership = requireManager(token, userId, businessId);
		CampaignRow existing = campaignRepository.findById(businessId, campaignId)
				.orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "CAMPAIGN_NOT_FOUND",
						"Không tìm thấy kịch bản chăm sóc khách hàng để xóa."));
		verifyCampaignBranchAccess(token, membership, businessId, existing.branchId(), true);
		boolean deleted = campaignRepository.delete(businessId, campaignId);
		if (!deleted) {
			throw new ApiException(HttpStatus.NOT_FOUND, "CAMPAIGN_NOT_FOUND",
					"Không tìm thấy kịch bản chăm sóc khách hàng để xóa.");
		}
	}

	public ExecuteCampaignResponse execute(String token, UUID userId, UUID businessId, UUID campaignId,
			boolean dryRun) {
		MembershipRow membership = dryRun
				? requireMembership(token, userId, businessId)
				: requireManager(token, userId, businessId);
		CampaignRow campaign = campaignRepository.findById(businessId, campaignId)
				.orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "CAMPAIGN_NOT_FOUND",
						"Không tìm thấy kịch bản chăm sóc khách hàng."));
		verifyCampaignBranchAccess(token, membership, businessId, campaign.branchId(), !dryRun);
		if (!dryRun && !campaign.isEnabled()) {
			throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, "CAMPAIGN_DISABLED",
					"Kịch bản đang tắt. Vui lòng bật kịch bản trước khi gửi tin nhắn.");
		}

		String brandName = resolveBrandName(membership);
		Instant now = Instant.now();
		UUID candidateBranchId = campaign.branchId();
		if (candidateBranchId == null && !isBusinessWideRole(membership.roleName())) {
			List<BranchRow> assigned = accountRepository.findBranches(token, businessId);
			if (assigned.size() == 1) {
				candidateBranchId = assigned.get(0).id();
			}
		}
		List<CustomerCandidateRow> candidates = campaignRepository.findCustomerCandidates(businessId, candidateBranchId);
		List<EligibleCustomerPreviewDto> recipients = evaluateRecipients(campaign, candidates, brandName, now);
		int matchedCount = recipients.size();

		int sentCount = 0;
		if (!dryRun) {
			recipients = queueMessages(campaign, candidates, brandName, now);
			sentCount = recipients.size();
			campaignRepository.recordExecution(businessId, campaignId, sentCount, now);
		}
		return new ExecuteCampaignResponse(
				campaign.id(),
				campaign.name(),
				campaign.triggerType(),
				campaign.channel(),
				dryRun,
				matchedCount,
				sentCount,
				dryRun ? 0 : matchedCount - sentCount,
				now,
				recipients);
	}

	/**
	 * Chạy mọi kịch bản đang bật (gọi từ {@link RetentionCampaignJob}). Chỉ chạy kịch bản có kênh gửi được tin thật,
	 * để không cấp mã rồi để tin hỏng hàng loạt mỗi ngày. Trả về số tin đã đưa vào hàng gửi.
	 */
	public int runEnabledCampaigns(Predicate<String> channelReady) {
		int queued = 0;
		for (EnabledCampaignRow enabled : campaignRepository.findEnabledCampaigns()) {
			try {
				CampaignRow campaign = campaignRepository.findById(enabled.businessId(), enabled.id()).orElse(null);
				if (campaign == null || !channelReady.test(messageChannel(campaign.channel()))) {
					continue;
				}
				Instant now = Instant.now();
				List<CustomerCandidateRow> candidates = campaignRepository.findCustomerCandidates(campaign.businessId(),
						campaign.branchId());
				int count = queueMessages(campaign, candidates, enabled.brandName(), now).size();
				campaignRepository.recordExecution(campaign.businessId(), campaign.id(), count, now);
				queued += count;
			}
			catch (RuntimeException ex) {
				// Một kịch bản lỗi không được chặn kịch bản của cơ sở khác.
				log.warn("Không chạy được kịch bản chăm sóc {}: {}", enabled.id(), ex.getMessage());
			}
		}
		return queued;
	}

	/** Cấp mã nếu cần rồi đưa tin vào hàng gửi; trả về những khách thực sự có tin. */
	private List<EligibleCustomerPreviewDto> queueMessages(CampaignRow campaign, List<CustomerCandidateRow> candidates,
			String brandName, Instant now) {
		int days = repeatAfterDays(campaign);
		Set<UUID> contacted = campaignRepository.findRecentlyContacted(campaign.id(), days);
		LocalDate today = now.atZone(VN_ZONE).toLocalDate();
		boolean needsVoucher = campaign.messageTemplate().contains("{voucher_code}")
				|| campaign.messageTemplate().contains("{expiry_date}");
		RewardRow reward = null;
		boolean rewardLoaded = false;
		// Kịch bản toàn cơ sở: khách ghé nhiều chi nhánh chỉ nhận một tin.
		Set<UUID> handled = new HashSet<>(contacted);
		List<EligibleCustomerPreviewDto> queued = new ArrayList<>();
		for (CustomerCandidateRow c : candidates) {
			if (matchCandidate(campaign, c, today, now) == null || !handled.add(c.customerId())) {
				continue;
			}
			CustomerCandidateRow target = c;
			if (needsVoucher && !hasVoucher(c)) {
				if (!rewardLoaded) {
					reward = campaignRepository.findReward(campaign.businessId(), campaign.rewardId()).orElse(null);
					rewardLoaded = true;
				}
				if (reward == null) {
					continue;
				}
				String code = "CARE-" + UUID.randomUUID().toString().replace("-", "").substring(0, 8)
					.toUpperCase(Locale.ROOT);
				Instant expiresAt = now.plus(VOUCHER_DAYS, ChronoUnit.DAYS);
				if (reward.expiresAt() != null && reward.expiresAt().isBefore(expiresAt)) {
					expiresAt = reward.expiresAt();
				}
				campaignRepository.issueVoucher(reward.id(), c.customerId(), code, expiresAt);
				target = new CustomerCandidateRow(c.customerId(), c.customerName(), c.customerPhone(), c.segment(),
						c.lastInteractionAt(), c.birthday(), code, expiresAt);
			}
			EligibleCustomerPreviewDto message = toRecipient(campaign, target, brandName, today, now);
			if (campaignRepository.enqueueMessage(campaign.id(), c.customerId(), messageChannel(campaign.channel()),
					message.renderedMessage(), days)) {
				queued.add(message);
			}
		}
		return queued;
	}

	private static boolean hasVoucher(CustomerCandidateRow c) {
		return c.voucherCode() != null && !c.voucherCode().isBlank();
	}

	private static String messageChannel(String campaignChannel) {
		return RetentionCampaignDtos.CHANNEL_ZALO_OA.equals(campaignChannel) ? "ZALO" : "SMS";
	}

	/** Số ngày phải chờ trước khi gửi lại cùng kịch bản cho một khách. */
	private static int repeatAfterDays(CampaignRow campaign) {
		return switch (campaign.triggerType()) {
			case RetentionCampaignDtos.TRIGGER_BIRTHDAY -> 300;
			case RetentionCampaignDtos.TRIGGER_INACTIVE_30_DAYS -> Math.max(7, campaign.triggerDays());
			default -> campaign.triggerDays() + 1;
		};
	}

	public byte[] exportExcel(String token, UUID userId, UUID businessId, UUID branchId) {
		MembershipRow membership = requireMembership(token, userId, businessId);
		if (branchId != null) {
			verifyBranchAccess(token, businessId, branchId);
		}
		String brandName = resolveBrandName(membership);
		List<CampaignRow> campaigns = campaignRepository.findByBusiness(businessId, branchId);
		UUID candidateBranchId = branchId;
		if (branchId == null && !isBusinessWideRole(membership.roleName())) {
			List<BranchRow> assigned = accountRepository.findBranches(token, businessId);
			Set<UUID> allowed = assigned.stream().map(BranchRow::id).collect(Collectors.toSet());
			campaigns = campaigns.stream()
					.filter(c -> c.branchId() == null || allowed.contains(c.branchId()))
					.toList();
			if (assigned.size() == 1) {
				candidateBranchId = assigned.get(0).id();
			}
		}
		List<CustomerCandidateRow> candidates = campaignRepository.findCustomerCandidates(businessId, candidateBranchId);
		Instant now = Instant.now();
		Map<UUID, DeliveryStats> stats = campaignRepository.findDeliveryStats(businessId);

		try (XSSFWorkbook workbook = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
			CellStyle headerStyle = workbook.createCellStyle();
			Font bold = workbook.createFont();
			bold.setBold(true);
			headerStyle.setFont(bold);

			// Sheet 1: Danh sách kịch bản chăm sóc tự động
			Sheet campaignSheet = workbook.createSheet("KichBanChamSoc");
			String[] cHeaders = {
					"STT", "Tên kịch bản", "Loại kích hoạt", "Số ngày", "Kênh gửi",
					"Ưu đãi đính kèm", "Trạng thái", "Tổng đã gửi", "Lần chạy gần nhất", "Mẫu tin nhắn"
			};
			writeHeaderRow(campaignSheet, cHeaders, headerStyle);
			int rowIdx = 1;
			for (CampaignRow c : campaigns) {
				Row row = campaignSheet.createRow(rowIdx++);
				row.createCell(0).setCellValue(rowIdx - 1);
				row.createCell(1).setCellValue(safe(c.name()));
				row.createCell(2).setCellValue(triggerLabel(c.triggerType()));
				row.createCell(3).setCellValue(c.triggerDays());
				row.createCell(4).setCellValue(channelLabel(c.channel()));
				row.createCell(5).setCellValue(safe(c.rewardLabel()));
				row.createCell(6).setCellValue(c.isEnabled() ? "Đang bật" : "Đang tắt");
				row.createCell(7).setCellValue(toDto(c, stats.get(c.id())).totalSentCount());
				row.createCell(8).setCellValue(c.lastRunAt() != null ? DATETIME_FMT.format(c.lastRunAt()) : "-");
				row.createCell(9).setCellValue(safe(c.messageTemplate()));
			}

			// Sheet 2: Danh sách khách hàng đủ điều kiện chăm sóc
			Sheet customerSheet = workbook.createSheet("KhachHangDuDieuKien");
			String[] uHeaders = {
					"STT", "Kịch bản áp dụng", "Kênh", "Tên khách hàng", "Số điện thoại",
					"Phân nhóm", "Lý do đủ điều kiện", "Mã voucher", "Nội dung tin nhắn dự kiến"
			};
			writeHeaderRow(customerSheet, uHeaders, headerStyle);
			int uIdx = 1;
			for (CampaignRow c : campaigns) {
				List<EligibleCustomerPreviewDto> recipients = evaluateRecipients(c, candidates, brandName, now);
				for (EligibleCustomerPreviewDto r : recipients) {
					Row row = customerSheet.createRow(uIdx++);
					row.createCell(0).setCellValue(uIdx - 1);
					row.createCell(1).setCellValue(safe(c.name()));
					row.createCell(2).setCellValue(channelLabel(c.channel()));
					row.createCell(3).setCellValue(safe(r.customerName()));
					row.createCell(4).setCellValue(safe(r.customerPhone()));
					row.createCell(5).setCellValue(safe(r.segment()));
					row.createCell(6).setCellValue(safe(r.matchReason()));
					row.createCell(7).setCellValue(safe(r.voucherCode()));
					row.createCell(8).setCellValue(safe(r.renderedMessage()));
				}
			}

			for (int i = 0; i < cHeaders.length; i++) {
				campaignSheet.setColumnWidth(i, i == 9 ? 14000 : 5200);
			}
			for (int i = 0; i < uHeaders.length; i++) {
				customerSheet.setColumnWidth(i, i == 8 ? 14000 : 5000);
			}

			workbook.write(out);
			return out.toByteArray();
		} catch (IOException ex) {
			throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "EXCEL_EXPORT_FAILED",
					"Không thể xuất file Excel dữ liệu chăm sóc khách hàng.");
		}
	}

	private List<EligibleCustomerPreviewDto> evaluateRecipients(CampaignRow campaign,
			List<CustomerCandidateRow> candidates, String brandName, Instant now) {
		LocalDate today = now.atZone(VN_ZONE).toLocalDate();
		List<EligibleCustomerPreviewDto> matched = new ArrayList<>();
		Set<UUID> seen = new HashSet<>();

		for (CustomerCandidateRow c : candidates) {
			if (matchCandidate(campaign, c, today, now) != null && seen.add(c.customerId())) {
				matched.add(toRecipient(campaign, c, brandName, today, now));
			}
		}
		return matched;
	}

	private EligibleCustomerPreviewDto toRecipient(CampaignRow campaign, CustomerCandidateRow c, String brandName,
			LocalDate today, Instant now) {
		// Khách chưa có mã: mã thật chỉ được cấp lúc gửi, bản xem trước nói rõ thay vì hiện mã không dùng được.
		String voucherCode = hasVoucher(c) ? c.voucherCode() : "[mã cấp khi gửi]";
		String expiryStr = DATE_FMT.format(c.voucherExpiresAt() != null ? c.voucherExpiresAt()
				: now.plus(VOUCHER_DAYS, ChronoUnit.DAYS));
		String rendered = renderTemplate(campaign.messageTemplate(),
				c.customerName() != null ? c.customerName() : "Quý khách", brandName, voucherCode, expiryStr);
		return new EligibleCustomerPreviewDto(c.customerId(), c.customerName(), c.customerPhone(), c.segment(),
				matchCandidate(campaign, c, today, now), voucherCode, rendered);
	}

	private String matchCandidate(CampaignRow campaign, CustomerCandidateRow c, LocalDate today, Instant now) {
		if (c.customerPhone() == null || c.customerPhone().isBlank()) {
			return null;
		}
		return switch (campaign.triggerType()) {
			case RetentionCampaignDtos.TRIGGER_BIRTHDAY -> {
				if (c.birthday() == null) {
					yield null;
				}
				LocalDate nextBirthday = c.birthday().withYear(today.getYear());
				if (nextBirthday.isBefore(today)) {
					nextBirthday = nextBirthday.plusYears(1);
				}
				long daysUntil = ChronoUnit.DAYS.between(today, nextBirthday);
				if (daysUntil >= 0 && daysUntil <= campaign.triggerDays()) {
					yield daysUntil == 0
							? "Sinh nhật hôm nay"
							: "Sắp đến sinh nhật trong " + daysUntil + " ngày";
				}
				yield null;
			}
			case RetentionCampaignDtos.TRIGGER_INACTIVE_30_DAYS -> {
				if (c.lastInteractionAt() == null) {
					yield null;
				}
				long inactiveDays = ChronoUnit.DAYS.between(c.lastInteractionAt(), now);
				if (inactiveDays >= campaign.triggerDays()) {
					yield "Chưa ghé lại " + inactiveDays + " ngày";
				}
				yield null;
			}
			case RetentionCampaignDtos.TRIGGER_VOUCHER_EXPIRING_3_DAYS -> {
				if (c.voucherExpiresAt() == null || c.voucherExpiresAt().isBefore(now)) {
					yield null;
				}
				long daysLeft = ChronoUnit.DAYS.between(now, c.voucherExpiresAt());
				if (daysLeft >= 0 && daysLeft <= campaign.triggerDays()) {
					yield "Voucher sắp hết hạn (còn " + Math.max(1, daysLeft) + " ngày)";
				}
				yield null;
			}
			default -> null;
		};
	}

	private ValidatedInput validateRequest(UpsertRetentionCampaignRequest request) {
		if (request == null) {
			throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, "VALIDATION_ERROR",
					"Thiếu thông tin kịch bản chăm sóc khách hàng.");
		}
		Map<String, String> fieldErrors = new LinkedHashMap<>();

		String name = request.name() == null ? "" : request.name().trim();
		if (name.isEmpty()) {
			fieldErrors.put("name", "Tên kịch bản không được để trống.");
		} else if (name.length() > 120) {
			fieldErrors.put("name", "Tên kịch bản tối đa 120 ký tự.");
		}

		String triggerType = request.triggerType() == null
				? ""
				: request.triggerType().trim().toUpperCase(Locale.ROOT);
		if (!VALID_TRIGGERS.contains(triggerType)) {
			fieldErrors.put("triggerType", "Loại kích hoạt phải là BIRTHDAY, INACTIVE_30_DAYS hoặc VOUCHER_EXPIRING_3_DAYS.");
		}

		String channel = request.channel() == null
				? ""
				: request.channel().trim().toUpperCase(Locale.ROOT);
		if (!VALID_CHANNELS.contains(channel)) {
			fieldErrors.put("channel", "Kênh gửi chỉ hỗ trợ ZALO_OA hoặc SMS.");
		}

		int triggerDays = request.triggerDays() != null ? request.triggerDays() : defaultTriggerDays(triggerType);
		if (RetentionCampaignDtos.TRIGGER_BIRTHDAY.equals(triggerType) && (triggerDays < 0 || triggerDays > 14)) {
			fieldErrors.put("triggerDays", "Kịch bản sinh nhật chỉ cho phép gửi trước từ 0 đến 14 ngày.");
		} else if (RetentionCampaignDtos.TRIGGER_INACTIVE_30_DAYS.equals(triggerType)
				&& (triggerDays < 7 || triggerDays > 365)) {
			fieldErrors.put("triggerDays", "Số ngày chưa ghé phải từ 7 đến 365 ngày.");
		} else if (RetentionCampaignDtos.TRIGGER_VOUCHER_EXPIRING_3_DAYS.equals(triggerType)
				&& (triggerDays < 1 || triggerDays > 30)) {
			fieldErrors.put("triggerDays", "Số ngày nhắc trước khi voucher hết hạn phải từ 1 đến 30 ngày.");
		}

		String template = request.messageTemplate() == null ? "" : request.messageTemplate().trim();
		if (template.length() < 10) {
			fieldErrors.put("messageTemplate", "Nội dung mẫu tin nhắn phải có ít nhất 10 ký tự.");
		} else if (template.length() > 1000) {
			fieldErrors.put("messageTemplate", "Nội dung mẫu tin nhắn tối đa 1000 ký tự.");
		}

		String rewardLabel = request.rewardLabel() == null ? null : request.rewardLabel().trim();
		if (rewardLabel != null && rewardLabel.length() > 120) {
			fieldErrors.put("rewardLabel", "Tên ưu đãi đính kèm tối đa 120 ký tự.");
		}

		if (!fieldErrors.isEmpty()) {
			throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, "VALIDATION_ERROR",
					fieldErrors.values().iterator().next());
		}

		boolean enabled = request.enabled() == null || request.enabled();
		return new ValidatedInput(request.branchId(), name, triggerType, triggerDays, channel,
				template, request.rewardId(), rewardLabel, enabled);
	}

	private MembershipRow requireMembership(String token, UUID userId, UUID businessId) {
		if (businessId == null) {
			throw new ApiException(HttpStatus.BAD_REQUEST, "BUSINESS_ID_REQUIRED", "Thiếu mã doanh nghiệp.");
		}
		return accountRepository.findActiveMemberships(token, userId).stream()
				.filter(m -> businessId.equals(m.businessId()))
				.findFirst()
				.orElseThrow(() -> new ApiException(HttpStatus.FORBIDDEN, "FORBIDDEN",
						"Bạn không có quyền truy cập doanh nghiệp này."));
	}

	private MembershipRow requireManager(String token, UUID userId, UUID businessId) {
		MembershipRow membership = requireMembership(token, userId, businessId);
		if (!canManage(membership)) {
			throw new ApiException(HttpStatus.FORBIDDEN, "FORBIDDEN",
					"Chỉ Chủ cơ sở hoặc Quản lý chi nhánh mới được cấu hình và gửi kịch bản chăm sóc tự động.");
		}
		return membership;
	}

	private static boolean canManage(MembershipRow membership) {
		String role = membership.roleName();
		return role != null && MANAGER_ROLES.contains(role.toUpperCase(Locale.ROOT));
	}

	private static boolean isBusinessWideRole(String roleName) {
		return "OWNER".equalsIgnoreCase(roleName)
				|| "SUPPORT_READONLY".equalsIgnoreCase(roleName)
				|| "PLATFORM_ADMIN".equalsIgnoreCase(roleName);
	}

	private void verifyBranchAccess(String token, UUID businessId, UUID branchId) {
		if (branchId == null) {
			return;
		}
		BranchRow branch = accountRepository.findBranch(token, branchId)
				.orElseThrow(() -> ApiException.notFound("BRANCH_NOT_FOUND", "Không tìm thấy chi nhánh."));
		if (!businessId.equals(branch.businessId())) {
			throw new ApiException(HttpStatus.FORBIDDEN, "BRANCH_FORBIDDEN", "Chi nhánh không thuộc cơ sở này.");
		}
	}

	private Set<UUID> allowedBranchIds(String token, UUID businessId) {
		return accountRepository.findBranches(token, businessId).stream()
				.map(BranchRow::id)
				.collect(Collectors.toSet());
	}

	private UUID resolveBranchForMutation(String token, MembershipRow membership, UUID businessId, UUID requestedBranchId) {
		if (requestedBranchId != null) {
			verifyBranchAccess(token, businessId, requestedBranchId);
			return requestedBranchId;
		}
		if (isBusinessWideRole(membership.roleName())) {
			return null;
		}
		List<BranchRow> assigned = accountRepository.findBranches(token, businessId);
		if (assigned.size() == 1) {
			return assigned.get(0).id();
		}
		if (assigned.isEmpty()) {
			throw new ApiException(HttpStatus.FORBIDDEN, "BRANCH_FORBIDDEN",
					"Bạn chưa được phân quyền chi nhánh nào để thao tác kịch bản chăm sóc.");
		}
		throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, "BRANCH_REQUIRED",
				"Vui lòng chọn chi nhánh áp dụng kịch bản chăm sóc.");
	}

	private void verifyCampaignBranchAccess(String token, MembershipRow membership, UUID businessId,
			UUID campaignBranchId, boolean forMutation) {
		if (isBusinessWideRole(membership.roleName())) {
			return;
		}
		if (campaignBranchId != null) {
			verifyBranchAccess(token, businessId, campaignBranchId);
			return;
		}
		if (forMutation) {
			throw new ApiException(HttpStatus.FORBIDDEN, "BRANCH_FORBIDDEN",
					"Chỉ Chủ cơ sở mới được chỉnh sửa, gửi hoặc xóa kịch bản áp dụng toàn cơ sở.");
		}
	}

	private static String resolveBrandName(MembershipRow membership) {
		if (membership.businesses() != null) {
			if (membership.businesses().displayName() != null && !membership.businesses().displayName().isBlank()) {
				return membership.businesses().displayName();
			}
			if (membership.businesses().brandName() != null && !membership.businesses().brandName().isBlank()) {
				return membership.businesses().brandName();
			}
		}
		return "CX-SHIELD";
	}

	private static int defaultTriggerDays(String triggerType) {
		return switch (triggerType) {
			case RetentionCampaignDtos.TRIGGER_INACTIVE_30_DAYS -> 30;
			case RetentionCampaignDtos.TRIGGER_VOUCHER_EXPIRING_3_DAYS -> 3;
			default -> 0;
		};
	}

	private static String renderTemplate(String template, String customerName, String brandName,
			String voucherCode, String expiryDate) {
		return template
				.replace("{customer_name}", customerName)
				.replace("{brand_name}", brandName)
				.replace("{voucher_code}", voucherCode)
				.replace("{expiry_date}", expiryDate);
	}

	private static String triggerLabel(String triggerType) {
		return switch (triggerType) {
			case RetentionCampaignDtos.TRIGGER_BIRTHDAY -> "Chúc mừng sinh nhật";
			case RetentionCampaignDtos.TRIGGER_INACTIVE_30_DAYS -> "Quay lại sau N ngày chưa ghé";
			case RetentionCampaignDtos.TRIGGER_VOUCHER_EXPIRING_3_DAYS -> "Nhắc voucher sắp hết hạn";
			default -> triggerType;
		};
	}

	private static String channelLabel(String channel) {
		return RetentionCampaignDtos.CHANNEL_ZALO_OA.equals(channel) ? "Zalo OA" : "SMS";
	}

	private static void writeHeaderRow(Sheet sheet, String[] headers, CellStyle style) {
		Row header = sheet.createRow(0);
		for (int i = 0; i < headers.length; i++) {
			Cell cell = header.createCell(i);
			cell.setCellValue(headers[i]);
			cell.setCellStyle(style);
		}
	}

	private static String safe(String value) {
		return value == null ? "" : value;
	}

	private RetentionCampaignDto toDto(CampaignRow row, DeliveryStats stats) {
		return new RetentionCampaignDto(
				row.id(),
				row.businessId(),
				row.branchId(),
				row.name(),
				row.triggerType(),
				row.triggerDays(),
				row.channel(),
				row.messageTemplate(),
				row.rewardId(),
				row.rewardLabel(),
				row.isEnabled(),
				row.lastRunAt(),
				row.lastSentCount(),
				stats != null ? stats.sent() : campaignRepository.countsWithoutQueue() ? row.totalSentCount() : 0,
				stats != null ? stats.pending() : 0,
				stats != null ? stats.failed() : 0,
				stats != null ? stats.lastError() : null,
				row.createdAt(),
				row.updatedAt());
	}

	private record ValidatedInput(
			UUID branchId,
			String name,
			String triggerType,
			int triggerDays,
			String channel,
			String messageTemplate,
			UUID rewardId,
			String rewardLabel,
			boolean enabled) {
	}
}
