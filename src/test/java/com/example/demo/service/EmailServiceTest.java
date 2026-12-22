package com.example.demo.service;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class EmailServiceTest {

    @Test
    void sendsVerificationCodeToRequestedEmail() {
        JavaMailSender mailSender = mock(JavaMailSender.class);
        EmailService emailService = new EmailService(
                mailSender, "shop@gmail.com", "shop@gmail.com", "app-password");

        emailService.sendVerificationCode("customer@gmail.com", "123456");

        ArgumentCaptor<SimpleMailMessage> message = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(mailSender).send(message.capture());
        assertEquals("shop@gmail.com", message.getValue().getFrom());
        assertEquals("customer@gmail.com", message.getValue().getTo()[0]);
        assertEquals("Your NANG Slingshot Shop sign-in code", message.getValue().getSubject());
        assertTrue(message.getValue().getText().contains("123456"));
    }

    @Test
    void failsClearlyWhenEmailSenderIsNotConfigured() {
        JavaMailSender mailSender = mock(JavaMailSender.class);
        EmailService emailService = new EmailService(mailSender, "", "", "");

        IllegalStateException exception = assertThrows(IllegalStateException.class,
                () -> emailService.sendVerificationCode("customer@gmail.com", "123456"));

        assertEquals("Email sending is not configured. Set BREVO_SMTP_LOGIN, BREVO_SMTP_KEY, and MAIL_FROM.",
                exception.getMessage());
        verify(mailSender, never()).send(any(SimpleMailMessage.class));
    }
}
