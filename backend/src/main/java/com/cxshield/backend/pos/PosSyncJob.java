package com.cxshield.backend.pos;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.cxshield.backend.config.SmokeTestMode;
import com.cxshield.backend.db.Db;

/**
 * Định kỳ kéo hoá đơn mới từ KiotViet (E10.1), dùng khi webhook chưa tới được máy chủ (chạy local, mất mạng).
 * Chu kỳ cấu hình qua {@code cxshield.pos.sync-interval-ms}; đặt {@code cxshield.pos.sync-enabled=false} để tắt.
 */
@Component
public class PosSyncJob {

	private static final Logger log = LoggerFactory.getLogger(PosSyncJob.class);

	private final PosIntegrationService service;
	private final Db db;
	private final SmokeTestMode smokeTestMode;
	private final boolean enabled;

	public PosSyncJob(PosIntegrationService service, Db db,
			@Autowired(required = false) SmokeTestMode smokeTestMode,
			@Value("${cxshield.pos.sync-enabled:true}") boolean enabled) {
		this.service = service;
		this.db = db;
		this.smokeTestMode = smokeTestMode;
		this.enabled = enabled;
	}

	@Scheduled(fixedDelayString = "${cxshield.pos.sync-interval-ms:600000}", initialDelay = 120_000)
	public void run() {
		if (!enabled || db == null || !db.isEnabled() || (smokeTestMode != null && smokeTestMode.isEnabled())) {
			return;
		}
		try {
			int synced = service.syncAllKiotViet();
			if (synced > 0) {
				log.info("Đã đồng bộ hoá đơn cho {} kết nối KiotViet.", synced);
			}
		}
		catch (RuntimeException ex) {
			log.warn("Job đồng bộ POS lỗi: {}", ex.getMessage());
		}
	}

}
