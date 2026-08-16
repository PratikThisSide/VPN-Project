package com.openmesh.vpn.application.users;

import com.openmesh.vpn.application.ports.UserRepositoryPort;
import com.openmesh.vpn.domain.common.DomainErrorCode;
import com.openmesh.vpn.domain.common.DomainException;
import com.openmesh.vpn.domain.user.UserAccount;
import com.openmesh.vpn.domain.user.UserId;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AccountQueryService {

    private final UserRepositoryPort users;

    public AccountQueryService(UserRepositoryPort users) {
        this.users = users;
    }

    @Transactional(readOnly = true)
    public UserAccount me(UserId userId) {
        return users.findById(userId)
                .orElseThrow(() -> new DomainException(DomainErrorCode.RESOURCE_NOT_FOUND, "User not found"));
    }

    @Transactional
    public UserAccount updateProfile(UserId userId, ProfileUpdate update) {
        var user = me(userId);
        var updated = new UserAccount(user.id(), user.email(),
                update.displayName() == null ? user.displayName() : update.displayName(),
                user.passwordHash(), user.emailVerifiedAt(), user.status(),
                update.telemetryEnabled() == null ? user.telemetryEnabled() : update.telemetryEnabled(),
                user.lastLoginAt(), user.createdAt(), user.updatedAt(), user.roles());
        return users.save(updated);
    }

    public record ProfileUpdate(String displayName, Boolean telemetryEnabled) {
    }
}