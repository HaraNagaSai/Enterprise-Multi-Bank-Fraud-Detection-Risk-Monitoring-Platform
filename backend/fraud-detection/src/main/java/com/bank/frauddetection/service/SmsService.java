package com.bank.frauddetection.service;

import com.twilio.Twilio;
import com.twilio.exception.ApiException;
import com.twilio.rest.api.v2010.account.Message;
import com.twilio.type.PhoneNumber;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * Sends SMS OTP codes via Twilio.
 * Twilio supports international phone numbers in E.164 format (+CountryCode Number).
 * Falls back gracefully when SMS is disabled or Twilio credentials are not set.
 */
@Service
public class SmsService {

    private static final Logger log = LoggerFactory.getLogger(SmsService.class);

    @Value("${app.sms.enabled:false}")
    private boolean smsEnabled;

    @Value("${app.sms.twilio.account-sid:}")
    private String accountSid;

    @Value("${app.sms.twilio.auth-token:}")
    private String authToken;

    @Value("${app.sms.twilio.from-number:}")
    private String fromNumber;

    /**
     * Sends a password reset OTP via SMS.
     * toPhone must be in E.164 format e.g. +919346251951
     * Supports all countries where Twilio SMS is available.
     */
    public void sendPasswordResetOtp(String toPhone, String otp) {
        if (!smsEnabled || accountSid.isBlank() || authToken.isBlank()) {
            log.info("SMS_DISABLED — password reset OTP for {} : {}", toPhone, otp);
            return;
        }
        try {
            Twilio.init(accountSid, authToken);
            Message message = Message.creator(
                    new PhoneNumber(toPhone),
                    new PhoneNumber(fromNumber),
                    "SecureBank: Your password reset code is " + otp +
                    ". Valid for 15 minutes. Do not share this code."
            ).create();
            log.info("SMS_SENT sid={} to={}", message.getSid(), toPhone);
        } catch (ApiException e) {
            log.error("SMS_FAILED to={} twilioCode={} msg={}", toPhone, e.getCode(), e.getMessage());
        } catch (Exception e) {
            log.error("SMS_FAILED to={} error={}", toPhone, e.getMessage());
        }
    }

    /**
     * Validates that a phone number is in valid E.164 format.
     * E.164: starts with +, followed by 7-15 digits. No spaces or dashes.
     * This covers all valid international numbers per ITU-T recommendation.
     */
    public static boolean isValidE164(String phone) {
        return phone != null && phone.matches("^\\+[1-9]\\d{6,14}$");
    }
}
