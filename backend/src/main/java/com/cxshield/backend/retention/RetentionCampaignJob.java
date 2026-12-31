package com.cxshield.backend.retention;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.cxshield.backend.reward.ThankYouSender;

/** Mỗi sáng tự chạy các kịch bản chăm sóc khách đang bật; tin được gửi qua hàng đợi outbound_messages. */
@Component
public class RetentionCampaignJob {

	private static final Logger log = LoggerFactory.getLogger(RetentionCampaignJob.class);

	private final RetentionCampaignService service;
	private final ThankYouSender sender;
	private final boolean enabled;

	public RetentionCampaignJob(RetentionCampaignService service, ThankYouSender sender,
			@Value("${cxshield.retention.auto-run-enabled:true}") boolean enabled) {
		this.service = service;
		this.sender = sender;
		this.enabled = enabled;
	}

	@Scheduled(cron = "${cxshield.retention.cron:0 0 9 * * *}", zone = "Asia/Ho_Chi_Minh")
	public void run() {
		if (!enabled) {
			return;
		}
		try {
			int queued = service.runEnabledCampaigns(sender::isReady);
			if (queued > 0) {
				log.info("Đã đưa {} tin chăm sóc khách vào hàng gửi.", queued);
			}
		}
		catch (RuntimeException ex) {
			log.warn("Job chăm sóc khách lỗi: {}", ex.getMessage());
		}
	}

}
