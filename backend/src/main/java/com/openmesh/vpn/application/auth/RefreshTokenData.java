package com.openmesh.vpn.application.auth;

import com.openmesh.vpn.domain.user.UserId;

import java.time.Instant;

public record RefreshTokenData(
        String id,
        UserId userId,
        String tokenHash,
        String familyId,
        Instant expiresAt,
        Instant revokedAt,
        String replacedById,
        String ipAddress,
        String userAgent,
        Instant createdAt
) {

    public boolean isExpired(Instant at) {
        return expiresAt == null || expiresAt.isBefore(at);
    }

    public boolean isRevoked() {
        return revokedAt != null;
    }

    public RefreshTokenData withReplacedBy(String replacementId) {
        return new RefreshTokenData(id, userId, tokenHash, familyId, expiresAt,
                Instant.now(), replacementId, ipAddress, userAgent, createdAt);
    }
}