package com.cxshield.backend.review.autoreply;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.cxshield.backend.config.SmokeTestMode;

/** E12.3: định kỳ trả lời các đánh giá 5 sao không lời đã qua thời gian trễ tự nhiên của quy tắc. */
@Component
public class AutoReplyJob {

	private static final Logger log = LoggerFactory.getLogger(AutoReplyJob.class);

	private final AutoReplyService service;
	private final boolean smokeMode;

	public AutoReplyJob(AutoReplyService service, @Autowired(required = false) SmokeTestMode smokeTestMode) {
		this.service = service;
		this.smokeMode = smokeTestMode != null && smokeTestMode.isEnabled();
	}

	@Scheduled(fixedDelayString = "${cxshield.auto-reply.interval-ms:300000}", initialDelay = 60_000)
	public void run() {
		if (smokeMode) {
			return;
		}
		try {
			int replied = service.runEnabledRules();
			if (replied > 0) {
				log.info("Đã tự động trả lời {} đánh giá 5 sao.", replied);
			}
		}
		catch (RuntimeException ex) {
			log.warn("Job trả lời 5 sao lỗi: {}", ex.getMessage());
		}
	}

}
