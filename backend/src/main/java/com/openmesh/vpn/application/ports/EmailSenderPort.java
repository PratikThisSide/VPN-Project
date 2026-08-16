package com.openmesh.vpn.application.ports;

import com.openmesh.vpn.domain.user.Email;

public interface EmailSenderPort {

    void sendEmailVerification(Email to, String verificationToken);

    void sendPasswordReset(Email to, String resetToken);
}