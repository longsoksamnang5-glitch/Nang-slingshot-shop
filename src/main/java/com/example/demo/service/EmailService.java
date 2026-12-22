package com.example.demo.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;

@Service
public class EmailService {

    private static final Logger logger = LoggerFactory.getLogger(EmailService.class);

    private final JavaMailSender mailSender;
    private final String fromAddress;
    private final boolean usernameConfigured;
    private final boolean passwordConfigured;
    private final boolean configured;

    public EmailService(JavaMailSender mailSender,
                        @Value("${spring.mail.from:}") String fromAddress,
                        @Value("${spring.mail.username:}") String username,
                        @Value("${spring.mail.password:}") String password) {
        this.mailSender = mailSender;
        this.fromAddress = fromAddress;
        this.usernameConfigured = isPresent(username);
        this.passwordConfigured = isPresent(password);
        this.configured = isPresent(fromAddress) && usernameConfigured && passwordConfigured;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void logConfigurationPresence() {
        logger.info("SMTP environment configured (BREVO_SMTP_LOGIN={}, BREVO_SMTP_KEY={}, MAIL_FROM={})",
                usernameConfigured, passwordConfigured, isPresent(fromAddress));
    }

    public void sendVerificationCode(String email, String code) {
        validateConfiguration();

        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(fromAddress);
        message.setTo(email);
        message.setSubject("Your NANG Slingshot Shop sign-in code");
        message.setText("""
                Your verification code is: %s

                This code expires in 5 minutes. If you did not request it, ignore this email.
                """.formatted(code));
        mailSender.send(message);
    }

    public void validateConfiguration() {
        if (!configured) {
            throw new IllegalStateException(
                    "Email sending is not configured. Set BREVO_SMTP_LOGIN, BREVO_SMTP_KEY, and MAIL_FROM.");
        }
    }

    private static boolean isPresent(String value) {
        return value != null && !value.isBlank();
    }
}
