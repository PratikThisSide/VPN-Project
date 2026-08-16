package com.openmesh.vpn.application.ports;

import com.openmesh.vpn.domain.user.PasswordHash;

public interface PasswordEncoderPort {

    PasswordHash encode(String rawPassword);

    boolean matches(String rawPassword, PasswordHash hash);
}