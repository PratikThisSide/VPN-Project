package com.openmesh.vpn.domain.user;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.Set;

public record UserAccount(
        UserId id,
        Email email,
        String displayName,
        PasswordHash passwordHash,
        Instant emailVerifiedAt,
        UserStatus status,
        boolean telemetryEnabled,
        Instant lastLoginAt,
        LocalDateTime createdAt,
        LocalDateTime updatedAt,
        Set<Role> roles
) {

    public boolean isActive() {
        return status == UserStatus.ACTIVE;
    }

    public boolean hasRole(Role role) {
        return roles != null && roles.contains(role);
    }

    public boolean isEmailVerified() {
        return emailVerifiedAt != null;
    }

    public UserAccount withLastLogin(Instant at) {
        return new UserAccount(id, email, displayName, passwordHash, emailVerifiedAt, status,
                telemetryEnabled, at, createdAt, updatedAt, roles);
    }

    public UserAccount withEmailVerified(Instant at) {
        return new UserAccount(id, email, displayName, passwordHash, at, status,
                telemetryEnabled, lastLoginAt, createdAt, updatedAt, roles);
    }

    public UserAccount withPassword(PasswordHash newHash) {
        return new UserAccount(id, email, displayName, newHash, emailVerifiedAt, status,
                telemetryEnabled, lastLoginAt, createdAt, updatedAt, roles);
    }
}