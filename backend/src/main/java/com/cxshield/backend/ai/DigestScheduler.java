package com.cxshield.backend.ai;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Mỗi 15 phút kiểm tra cơ sở đến hạn nhận bản tin AI (E11.3). Tắt bằng AI_DIGEST_ENABLED=false. */
@Component
public class DigestScheduler {

	private final DigestService service;
	private final boolean enabled;

	public DigestScheduler(DigestService service, @Value("${cxshield.ai.digest-enabled:true}") boolean enabled) {
		this.service = service;
		this.enabled = enabled;
	}

	@Scheduled(fixedDelayString = "${cxshield.ai.digest-interval-ms:900000}", initialDelay = 180_000)
	public void run() {
		if (enabled) {
			service.runDue();
		}
	}

}
