package com.cxshield.backend.ai;

import java.util.List;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;

import com.cxshield.backend.config.CxShieldProperties;

/** Gửi bản tin AI qua SMTP (MAIL_HOST / MAIL_FROM). Chưa cấu hình thì báo lỗi rõ, không giả vờ đã gửi. */
@Component
public class DigestMailer {

	private final ObjectProvider<JavaMailSender> mailSender;
	private final CxShieldProperties.Mail mail;

	public DigestMailer(ObjectProvider<JavaMailSender> mailSender, CxShieldProperties properties) {
		this.mailSender = mailSender;
		this.mail = properties.mail();
	}

	public boolean configured() {
		return mailSender.getIfAvailable() != null && mail != null && mail.enabled();
	}

	/** @throws IllegalStateException kèm thông điệp tiếng Việt khi không gửi được */
	public void send(List<String> recipients, String subject, String text) {
		JavaMailSender sender = mailSender.getIfAvailable();
		if (sender == null || mail == null || !mail.enabled()) {
			throw new IllegalStateException("Hệ thống chưa cấu hình máy chủ gửi email (MAIL_HOST / MAIL_FROM).");
		}
		SimpleMailMessage message = new SimpleMailMessage();
		message.setFrom(mail.from());
		message.setTo(recipients.toArray(String[]::new));
		message.setSubject(subject);
		message.setText(text);
		try {
			sender.send(message);
		}
		catch (MailException ex) {
			throw new IllegalStateException("Không gửi được email bản tin: " + ex.getClass().getSimpleName());
		}
	}

}
