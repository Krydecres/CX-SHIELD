package com.cxshield.backend.pos;

import java.util.Map;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Điểm nhận webhook hoá đơn từ POS (E10.1). Công khai (nằm dưới /api/v1/public/**), xác thực bằng mã webhook
 * trong URL và chữ ký X-Hub-Signature nếu đã đăng ký webhook KiotViet.
 */
@RestController
@RequestMapping("/api/v1/public/pos/webhooks")
public class PosWebhookController {

	private final PosIntegrationService service;

	public PosWebhookController(PosIntegrationService service) {
		this.service = service;
	}

	@PostMapping("/{inboundToken}")
	public ResponseEntity<Map<String, Object>> receive(@PathVariable String inboundToken,
			@RequestHeader(value = "X-Hub-Signature", required = false) String signature,
			@RequestBody(required = false) String rawBody) {
		PosIntegrationService.WebhookResult result = service.handleWebhook(inboundToken, signature, rawBody);
		return ResponseEntity.status(result.httpStatus()).body(result.body());
	}

}
