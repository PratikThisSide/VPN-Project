package com.openmesh.vpn.infrastructure.persistence;

import com.openmesh.vpn.application.ports.OneTimeTokenStorePort;
import com.openmesh.vpn.domain.common.TimeSource;
import com.openmesh.vpn.domain.user.UserId;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

@Component
public class OneTimeTokenStoreAdapter implements OneTimeTokenStorePort {

    private final EmailVerificationTokenJpaRepository emailTokens;
    private final PasswordResetTokenJpaRepository resetTokens;
    private final TimeSource timeSource;

    public OneTimeTokenStoreAdapter(EmailVerificationTokenJpaRepository emailTokens,
                                    PasswordResetTokenJpaRepository resetTokens,
                                    TimeSource timeSource) {
        this.emailTokens = emailTokens;
        this.resetTokens = resetTokens;
        this.timeSource = timeSource;
    }

    @Override
    @Transactional
    public void save(String table, String tokenHash, UserId userId, Instant expiresAt) {
        UUID id = UUID.randomUUID();
        if ("email".equals(table)) {
            emailTokens.save(new EmailVerificationTokenEntity(id, userId.value(), tokenHash, expiresAt));
        } else if ("password_reset".equals(table)) {
            resetTokens.save(new PasswordResetTokenEntity(id, userId.value(), tokenHash, expiresAt));
        } else {
            throw new IllegalArgumentException("unknown token table: " + table);
        }
    }

    @Override
    @Transactional
    public Optional<OneTimeToken> findAndConsume(String table, String tokenHash, Instant at) {
        if ("email".equals(table)) {
            return emailTokens.findByTokenHashAndConsumedAtIsNull(tokenHash)
                    .filter(t -> !t.getExpiresAt().isBefore(at))
                    .map(t -> {
                        emailTokens.markConsumed(t.getId(), at);
                        return new OneTimeToken(t.getTokenHash(), new UserId(t.getUserId()), t.getExpiresAt());
                    });
        }
        if ("password_reset".equals(table)) {
            return resetTokens.findByTokenHashAndConsumedAtIsNull(tokenHash)
                    .filter(t -> !t.getExpiresAt().isBefore(at))
                    .map(t -> {
                        resetTokens.markConsumed(t.getId(), at);
                        return new OneTimeToken(t.getTokenHash(), new UserId(t.getUserId()), t.getExpiresAt());
                    });
        }
        return Optional.empty();
    }
}