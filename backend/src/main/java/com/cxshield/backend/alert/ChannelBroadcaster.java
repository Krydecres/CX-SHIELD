package com.cxshield.backend.alert;

import java.time.Clock;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import com.cxshield.backend.alert.AlertChannelRepository.AlertChannelRow;

/**
 * Gửi một tin tới các kênh cảnh báo đang bật của chi nhánh (Zalo Bot / Telegram / Email cấu hình ở D4-01) và ghi
 * mỗi lần gửi vào bảng notifications. Dùng cho bảng đua KPI, cảnh báo khẩn và bản tin định kỳ.
 * Gửi tuần tự trong luồng gọi; mỗi kênh có timeout riêng của bộ gửi.
 */
@Service
public class ChannelBroadcaster {

	private static final Logger log = LoggerFactory.getLogger(ChannelBroadcaster.class);
	private static final int MAX_ERROR_LENGTH = 300;

	private final AlertAdminRepository repository;
	private final Map<AlertChannelType, AlertSender> senders;
	private final Clock clock;

	@Autowired
	public ChannelBroadcaster(AlertAdminRepository repository, List<AlertSender> senders) {
		this(repository, senders, Clock.systemUTC());
	}

	ChannelBroadcaster(AlertAdminRepository repository, List<AlertSender> senders, Clock clock) {
		this.repository = repository;
		this.senders = senders.stream().collect(Collectors.toMap(AlertSender::type, Function.identity()));
		this.clock = clock;
	}

	/** Kết quả gửi tới một kênh. */
	public record Delivery(AlertChannelType type, String recipient, boolean sent, String error) {
	}

	/**
	 * @param types loại kênh được phép (rỗng = mọi loại đang bật)
	 * @param notificationType giá trị cột notifications.type, ví dụ KPI_LEADERBOARD
	 */
	public List<Delivery> broadcast(UUID branchId, Set<AlertChannelType> types, String notificationType, String subject,
			String text, int severity) {
		List<Delivery> result = new ArrayList<>();
		for (AlertChannelRow channel : repository.findEnabledChannels(branchId)) {
			if (!types.isEmpty() && !types.contains(channel.type())) {
				continue;
			}
			AlertSender sender = senders.get(channel.type());
			if (sender == null) {
				continue;
			}
			Map<String, Object> values = new LinkedHashMap<>();
			values.put("business_id", channel.businessId());
			values.put("branch_id", channel.branchId());
			values.put("channel_id", channel.id());
			values.put("recipient", sender.recipient(channel));
			values.put("type", notificationType);
			values.put("title", subject);
			values.put("content", text);
			values.put("severity", severity);
			String error = null;
			try {
				sender.send(channel, subject, text);
				values.put("status", "SENT");
				values.put("sent_at", clock.instant().toString());
			}
			catch (AlertSendException ex) {
				error = truncate(ex.getMessage());
			}
			catch (RuntimeException ex) {
				log.error("Lỗi khi gửi {} qua {}: {}", notificationType, channel.type(), ex.getClass().getSimpleName());
				error = "Lỗi hệ thống khi gửi tin.";
			}
			if (error != null) {
				values.put("status", "FAILED");
				values.put("error_message", error);
			}
			try {
				repository.insertNotification(values);
			}
			catch (RuntimeException ex) {
				log.error("Không lưu được notifications {}: {}", notificationType, ex.getClass().getSimpleName());
			}
			result.add(new Delivery(channel.type(), sender.recipient(channel), error == null, error));
		}
		return result;
	}

	private static String truncate(String message) {
		if (message == null) {
			return "Gửi thất bại.";
		}
		return message.length() <= MAX_ERROR_LENGTH ? message : message.substring(0, MAX_ERROR_LENGTH);
	}

}
