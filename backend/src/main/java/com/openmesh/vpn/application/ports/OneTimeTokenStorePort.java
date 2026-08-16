package com.openmesh.vpn.application.ports;

import com.openmesh.vpn.application.auth.RefreshTokenData;
import com.openmesh.vpn.domain.user.UserId;

import java.util.Optional;

public interface OneTimeTokenStorePort {

    void save(String table, String tokenHash, UserId userId, java.time.Instant expiresAt);

    Optional<OneTimeToken> findAndConsume(String table, String tokenHash, java.time.Instant at);

    record OneTimeToken(String tokenHash, UserId userId, java.time.Instant expiresAt) {
    }
}