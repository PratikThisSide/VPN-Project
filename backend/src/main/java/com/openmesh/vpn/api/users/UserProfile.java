package com.openmesh.vpn.api.users;

import com.openmesh.vpn.domain.user.UserAccount;

import java.time.Instant;
import java.util.UUID;

public record UserProfile(UUID id, String email, String displayName, boolean emailVerified,
                          Instant emailVerifiedAt, Instant lastLoginAt, String status) {

    public static UserProfile of(UserAccount account) {
        return new UserProfile(account.id().value(), account.email().value(),
                account.displayName(), account.isEmailVerified(), account.emailVerifiedAt(),
                account.lastLoginAt(), account.status().name());
    }
}