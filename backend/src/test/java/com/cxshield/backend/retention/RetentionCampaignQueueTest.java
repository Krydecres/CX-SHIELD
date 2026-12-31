package com.cxshield.backend.retention;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.cxshield.backend.account.AccountRepository;
import com.cxshield.backend.retention.RetentionCampaignRepository.CampaignRow;
import com.cxshield.backend.retention.RetentionCampaignRepository.CustomerCandidateRow;
import com.cxshield.backend.retention.RetentionCampaignRepository.EnabledCampaignRow;
import com.cxshield.backend.retention.RetentionCampaignRepository.RewardRow;

/** E9.3: kịch bản chăm sóc phải đưa tin thật vào hàng gửi, không gửi trùng và không gửi mã giả. */
class RetentionCampaignQueueTest {

	private final UUID businessId = UUID.randomUUID();
	private final UUID campaignId = UUID.randomUUID();
	private final UUID customerId = UUID.randomUUID();
	private final UUID rewardId = UUID.randomUUID();
	private RetentionCampaignRepository repository;
	private RetentionCampaignService service;

	@BeforeEach
	void setUp() {
		Instant now = Instant.now();
		repository = mock(RetentionCampaignRepository.class);
		service = new RetentionCampaignService(mock(AccountRepository.class), repository);
		when(repository.findEnabledCampaigns())
			.thenReturn(List.of(new EnabledCampaignRow(campaignId, businessId, "Quán Thử")));
		when(repository.findById(businessId, campaignId)).thenReturn(Optional.of(new CampaignRow(campaignId, businessId,
				null, "Mời quay lại", RetentionCampaignDtos.TRIGGER_INACTIVE_30_DAYS, 30,
				RetentionCampaignDtos.CHANNEL_ZALO_OA, "Chào {customer_name}, dùng mã {voucher_code} tại {brand_name}.",
				null, null, true, null, 0, 0, null, now, now)));
		when(repository.findCustomerCandidates(businessId, null)).thenReturn(List.of(new CustomerCandidateRow(customerId,
				"Lan", "0901000111", "PROMOTERS", now.minus(40, ChronoUnit.DAYS), null, null, null)));
		when(repository.findRecentlyContacted(eq(campaignId), anyInt())).thenReturn(Set.of());
		when(repository.findReward(businessId, null)).thenReturn(Optional.of(new RewardRow(rewardId, null)));
		when(repository.enqueueMessage(any(), any(), anyString(), anyString(), anyInt())).thenReturn(true);
	}

	@Test
	void issuesRealVoucherThenQueuesZaloMessage() {
		assertThat(service.runEnabledCampaigns(channel -> true)).isEqualTo(1);

		verify(repository).issueVoucher(eq(rewardId), eq(customerId), contains("CARE-"), any());
		verify(repository).enqueueMessage(eq(campaignId), eq(customerId), eq("ZALO"),
				contains("Chào Lan, dùng mã CARE-"), eq(30));
		verify(repository).recordExecution(eq(businessId), eq(campaignId), eq(1), any());
	}

	@Test
	void skipsCustomerContactedRecently() {
		when(repository.findRecentlyContacted(eq(campaignId), anyInt())).thenReturn(Set.of(customerId));

		assertThat(service.runEnabledCampaigns(channel -> true)).isZero();
		verify(repository, never()).issueVoucher(any(), any(), any(), any());
		verify(repository, never()).enqueueMessage(any(), any(), any(), any(), anyInt());
	}

	@Test
	void doesNotSendFakeCodeWhenBusinessHasNoReward() {
		when(repository.findReward(businessId, null)).thenReturn(Optional.empty());

		assertThat(service.runEnabledCampaigns(channel -> true)).isZero();
		verify(repository, never()).enqueueMessage(any(), any(), any(), any(), anyInt());
	}

	@Test
	void automaticRunWaitsUntilChannelIsConfigured() {
		assertThat(service.runEnabledCampaigns(channel -> false)).isZero();
		verify(repository, never()).findCustomerCandidates(any(), any());
	}

}
