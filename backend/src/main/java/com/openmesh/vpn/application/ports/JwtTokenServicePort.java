package com.openmesh.vpn.application.ports;

import com.openmesh.vpn.domain.user.UserAccount;

import java.time.Duration;
import java.time.Instant;
import java.util.Set;

public interface JwtTokenServicePort {

    String issueAccessToken(UserAccount user, Instant issuedAt, Duration ttl);

    AccessTokenClaims parseAccessToken(String token);

    void blacklistJti(String jti, Duration ttl);

    record AccessTokenClaims(String jti, String subject, Set<String> roles, Instant expiresAt) {
    }
}