package com.openmesh.vpn.infrastructure.email;

import com.openmesh.vpn.application.ports.EmailSenderPort;
import com.openmesh.vpn.domain.user.Email;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

@Component
public class NoopEmailSender implements EmailSenderPort {

    private static final Logger log = LoggerFactory.getLogger(NoopEmailSender.class);

    @Override
    public void sendEmailVerification(Email to, String verificationToken) {
        log.info("email verification (SMTP not configured, logging only): to={} token={}", to,
                verificationToken);
    }

    @Override
    public void sendPasswordReset(Email to, String resetToken) {
        log.info("password reset (SMTP not configured, logging only): to={} token={}", to, resetToken);
    }
}