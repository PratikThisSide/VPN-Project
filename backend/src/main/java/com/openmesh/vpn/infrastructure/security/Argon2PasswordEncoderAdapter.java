package com.openmesh.vpn.infrastructure.security;

import com.openmesh.vpn.application.ports.PasswordEncoderPort;
import com.openmesh.vpn.domain.user.PasswordHash;
import org.springframework.security.crypto.argon2.Argon2PasswordEncoder;
import org.springframework.stereotype.Component;

@Component
public class Argon2PasswordEncoderAdapter implements PasswordEncoderPort {

    private final Argon2PasswordEncoder delegate;

    public Argon2PasswordEncoderAdapter() {
        this.delegate = Argon2PasswordEncoder.defaultsForSpringSecurity_v5_8();
    }

    @Override
    public PasswordHash encode(String rawPassword) {
        return new PasswordHash(delegate.encode(rawPassword));
    }

    @Override
    public boolean matches(String rawPassword, PasswordHash hash) {
        return delegate.matches(rawPassword, hash.value());
    }
}