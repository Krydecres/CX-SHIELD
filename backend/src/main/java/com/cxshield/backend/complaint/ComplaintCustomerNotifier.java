package com.cxshield.backend.complaint;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import com.cxshield.backend.reward.ThankYouSender;
import com.cxshield.backend.complaint.ComplaintRepository.ComplaintRow;
import com.cxshield.backend.complaint.ComplaintRepository.IncidentTicketRow;

@Service
public class ComplaintCustomerNotifier {
    private static final Logger log = LoggerFactory.getLogger(ComplaintCustomerNotifier.class);
    private final ComplaintTrackingTokenService tokens;
    private final ComplaintRepository repository;
    private final ThankYouSender sender;
    private final String frontendUrl;

    public ComplaintCustomerNotifier(ComplaintTrackingTokenService tokens, ComplaintRepository repository,
            ThankYouSender sender, @Value("${cxshield.frontend.url:http://localhost:3000}") String frontendUrl) {
        this.tokens = tokens;
        this.repository = repository;
        this.sender = sender;
        this.frontendUrl = frontendUrl;
    }

    public String trackingLink(UUID feedbackId, UUID businessId) {
        String base = frontendUrl == null ? "http://localhost:3000" : frontendUrl.trim().replaceAll("/+$", "");
        return base + "/#/complaint-tracking?token="
                + URLEncoder.encode(tokens.issue(feedbackId, businessId), StandardCharsets.UTF_8);
    }

    public void notifyStatus(ComplaintRow complaint, IncidentTicketRow ticket, UUID businessId, String status) {
        String label = ComplaintService.statusLabel(status);
        String link = trackingLink(complaint.id(), businessId);
        boolean compensation = ticket != null && ticket.compensationVoucherId() != null;
        String content = compensation
                ? "Cập nhật khiếu nại của bạn: " + label + ". Cơ sở xin lỗi vì trải nghiệm chưa tốt và đã ghi nhận đền bù cho bạn. Theo dõi tại " + link
                : "Cập nhật khiếu nại của bạn: " + label + ("RESOLVED".equals(status)
                        ? ". Cơ sở xin lỗi vì trải nghiệm chưa tốt và đã xử lý phản ánh của bạn. Theo dõi tại "
                        : ". Theo dõi tại ") + link;
        String delivery = "PENDING";
        String error = null;
        Instant sentAt = null;
        if (complaint.hasContactConsent() && complaint.customerPhone() != null && !complaint.customerPhone().isBlank()) {
            try {
                var result = sender.send("SMS", complaint.customerPhone(), content, null);
                delivery = result.simulated() ? "SIMULATED" : result.status();
                if ("SENT".equals(delivery)) sentAt = Instant.now();
                if ("FAILED".equals(result.status())) error = result.errorMessage();
            } catch (RuntimeException ex) {
                delivery = "FAILED";
                error = ex.getMessage();
                log.warn("Không thể gửi thông báo tiến độ khiếu nại {}: {}", complaint.id(), ex.getClass().getSimpleName());
            }
        }
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("feedback_id", complaint.id());
        row.put("ticket_id", ticket == null ? null : ticket.id());
        row.put("message_type", compensation ? "COMPENSATION" : "STATUS_UPDATE");
        row.put("body", content);
        row.put("delivery_status", delivery);
        row.put("sent_at", sentAt);
        row.put("error_message", error);
        repository.insertCustomerMessage(row);
    }
}
