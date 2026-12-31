package com.cxshield.backend.security;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;

import com.cxshield.backend.config.CxShieldProperties;

/** D6-01 / SCRUM-466: gửi mã khôi phục tài khoản qua email (MAIL_HOST / MAIL_FROM). */
@Component
public class RecoveryEmailSender {

	private static final Logger log = LoggerFactory.getLogger(RecoveryEmailSender.class);

	private final ObjectProvider<JavaMailSender> mailSender;
	private final CxShieldProperties.Mail mail;

	public RecoveryEmailSender(ObjectProvider<JavaMailSender> mailSender, CxShieldProperties properties) {
		this.mailSender = mailSender;
		this.mail = properties.mail();
	}

	public boolean isConfigured() {
		return mail != null && mail.enabled() && mailSender.getIfAvailable() != null;
	}

	/**
	 * Gửi ở luồng riêng: chờ SMTP sẽ làm email có thật phản hồi chậm hơn email không tồn tại,
	 * từ đó dò được tài khoản (SCRUM-585). Lỗi gửi chỉ ghi log, không trả ra ngoài.
	 */
	public void send(String to, String subject, String text) {
		JavaMailSender sender = mailSender.getIfAvailable();
		SimpleMailMessage message = new SimpleMailMessage();
		message.setFrom(mail.from());
		message.setTo(to);
		message.setSubject(subject);
		message.setText(text);
		Thread.startVirtualThread(() -> {
			try {
				sender.send(message);
			}
			catch (MailException ex) {
				log.warn("Không gửi được email mã khôi phục: {}", ex.getClass().getSimpleName());
			}
		});
	}

}
