package com.cxshield.backend.alert;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import com.cxshield.backend.alert.AlertChannelRepository.AlertChannelRow;
import com.cxshield.backend.alert.ChannelBroadcaster.Delivery;

class ChannelBroadcasterTest {

	private final UUID branchId = UUID.randomUUID();
	private final AlertAdminRepository repository = mock(AlertAdminRepository.class);
	private final AlertSender zalo = mock(AlertSender.class);
	private final AlertSender email = mock(AlertSender.class);

	private AlertChannelRow channel(AlertChannelType type) {
		return new AlertChannelRow(UUID.randomUUID(), UUID.randomUUID(), branchId, type, "token", "chat", null,
				"a@b.c", true, null);
	}

	private ChannelBroadcaster broadcaster() {
		when(zalo.type()).thenReturn(AlertChannelType.ZALO);
		when(email.type()).thenReturn(AlertChannelType.EMAIL);
		when(zalo.recipient(any())).thenReturn("Zalo ***");
		when(email.recipient(any())).thenReturn("a***@b.c");
		return new ChannelBroadcaster(repository, List.of(zalo, email),
				Clock.fixed(Instant.parse("2026-12-17T03:00:00Z"), ZoneOffset.UTC));
	}

	@Test
	void sendsOnlyToRequestedTypesAndRecordsNotification() {
		ChannelBroadcaster broadcaster = broadcaster();
		when(repository.findEnabledChannels(branchId))
			.thenReturn(List.of(channel(AlertChannelType.ZALO), channel(AlertChannelType.EMAIL)));

		List<Delivery> result = broadcaster.broadcast(branchId, Set.of(AlertChannelType.ZALO), "KPI_LEADERBOARD",
				"Tiêu đề", "Nội dung", 1);

		assertThat(result).hasSize(1);
		assertThat(result.get(0).sent()).isTrue();
		verify(zalo).send(any(), anyString(), anyString());
		verify(email, never()).send(any(), anyString(), anyString());
		@SuppressWarnings("unchecked")
		ArgumentCaptor<Map<String, Object>> captor = ArgumentCaptor.forClass(Map.class);
		verify(repository).insertNotification(captor.capture());
		assertThat(captor.getValue()).containsEntry("status", "SENT").containsEntry("type", "KPI_LEADERBOARD")
			.containsEntry("title", "Tiêu đề");
	}

	@Test
	void failureIsRecordedAndOtherChannelsStillSent() {
		ChannelBroadcaster broadcaster = broadcaster();
		when(repository.findEnabledChannels(branchId))
			.thenReturn(List.of(channel(AlertChannelType.ZALO), channel(AlertChannelType.EMAIL)));
		doThrow(new AlertSendException("Zalo từ chối")).when(zalo).send(any(), anyString(), anyString());

		List<Delivery> result = broadcaster.broadcast(branchId, Set.of(), "URGENT", "S", "T", 3);

		assertThat(result).extracting(Delivery::sent).containsExactly(false, true);
		assertThat(result.get(0).error()).isEqualTo("Zalo từ chối");
		verify(repository, times(2)).insertNotification(any());
	}

}
