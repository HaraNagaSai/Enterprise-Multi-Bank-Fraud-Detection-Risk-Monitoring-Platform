package com.bank.frauddetection.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;

/**
 * Sends transactional emails.
 * Falls back gracefully when mail is disabled or sender is unavailable.
 */
@Service
public class EmailService {

    private static final Logger log = LoggerFactory.getLogger(EmailService.class);

    @Value("${app.mail.enabled:false}")
    private boolean mailEnabled;

    @Value("${app.mail.from:no-reply@securebank.local}")
    private String fromAddress;

    private final JavaMailSender mailSender;

    public EmailService(JavaMailSender mailSender) {
        this.mailSender = mailSender;
    }

    /**
     * Sends a password reset OTP code via email.
     * Never throws — logs failure instead so the API always responds gracefully.
     */
    public void sendPasswordResetOtp(String toEmail, String otp) {
        if (!mailEnabled) {
            // In dev/test mode just log the OTP so it can be used without real mail
            log.info("MAIL_DISABLED — password reset OTP for {} : {}", toEmail, otp);
            return;
        }
        try {
            SimpleMailMessage message = new SimpleMailMessage();
            message.setFrom(fromAddress);
            message.setTo(toEmail);
            message.setSubject("SecureBank — Password Reset Code");
            message.setText(
                    "Your SecureBank password reset code is: " + otp + "\n\n" +
                    "This code expires in 15 minutes.\n" +
                    "If you did not request a password reset, please ignore this email.\n\n" +
                    "Do not share this code with anyone."
            );
            mailSender.send(message);
            log.info("PASSWORD_RESET_EMAIL sent to {}", toEmail);
        } catch (Exception e) {
            log.error("PASSWORD_RESET_EMAIL failed to {}: {}", toEmail, e.getMessage());
        }
    }
}
