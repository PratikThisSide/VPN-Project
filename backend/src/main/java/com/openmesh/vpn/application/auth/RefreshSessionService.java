package com.openmesh.vpn.application.auth;

import com.openmesh.vpn.application.audit.AuditEvent;
import com.openmesh.vpn.application.ports.AuditPort;
import com.openmesh.vpn.application.ports.JwtTokenServicePort;
import com.openmesh.vpn.application.ports.RefreshTokenStorePort;
import com.openmesh.vpn.application.ports.UserRepositoryPort;
import com.openmesh.vpn.domain.common.DomainErrorCode;
import com.openmesh.vpn.domain.common.DomainException;
import com.openmesh.vpn.domain.common.TimeSource;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.util.Map;
import java.util.UUID;

@Service
public class RefreshSessionService {

    private final RefreshTokenStorePort refreshTokens;
    private final JwtTokenServicePort jwtTokens;
    private final UserRepositoryPort users;
    private final AuditPort audit;
    private final TimeSource timeSource;
    private final Duration accessTtl;

    public RefreshSessionService(RefreshTokenStorePort refreshTokens, JwtTokenServicePort jwtTokens,
                                 UserRepositoryPort users, AuditPort audit, TimeSource timeSource,
                                 @Value("${openmesh.auth.access-token-ttl}") Duration accessTtl) {
        this.refreshTokens = refreshTokens;
        this.jwtTokens = jwtTokens;
        this.users = users;
        this.audit = audit;
        this.timeSource = timeSource;
        this.accessTtl = accessTtl;
    }

    @Transactional
    public Session refresh(String opaqueRefreshToken, AuthRequestContext ctx) {
        String hash = TokenFactory.sha256Hex(opaqueRefreshToken);
        var maybeToken = refreshTokens.findByHash(hash);

        if (maybeToken.isPresent() && maybeToken.get().isRevoked()) {
            RefreshTokenData revoked = maybeToken.get();
            audit.record(new AuditEvent(revoked.userId().value(), "USER",
                    "REFRESH_TOKEN_REUSE", "REFRESH_TOKEN", uuidOrNull(revoked.id()),
                    ctx.ipAddress(), ctx.userAgent(), AuditEvent.Outcome.FAILURE,
                    Map.of("familyId", revoked.familyId()), timeSource.now()));
            refreshTokens.revokeFamily(revoked.familyId());
            throw new DomainException(DomainErrorCode.UNAUTHORIZED, "Session invalidated — token reuse detected");
        }

        if (maybeToken.isEmpty() || maybeToken.get().isExpired(timeSource.now())) {
            throw new DomainException(DomainErrorCode.UNAUTHORIZED, "Session expired or invalid");
        }

        RefreshTokenData old = maybeToken.get();
        var user = users.findById(old.userId())
                .filter(u -> u.isActive())
                .orElseThrow(() -> new DomainException(DomainErrorCode.UNAUTHORIZED, "Account unavailable"));

        var issuedAt = timeSource.now();
        String accessToken = jwtTokens.issueAccessToken(user, issuedAt, accessTtl);

        String opaque = TokenFactory.opaqueToken();
        String newId = UUID.randomUUID().toString();
        RefreshTokenData replacement = new RefreshTokenData(
                newId, user.id(), TokenFactory.sha256Hex(opaque), old.familyId(),
                old.expiresAt(), null, null, ctx.ipAddress(), ctx.userAgent(), issuedAt);
        refreshTokens.save(replacement);
        refreshTokens.revoke(old.withReplacedBy(newId));

        audit.record(new AuditEvent(user.id().value(), "USER", "REFRESH_TOKEN", "REFRESH_TOKEN",
                UUID.fromString(newId), ctx.ipAddress(), ctx.userAgent(),
                AuditEvent.Outcome.SUCCESS, Map.of(), timeSource.now()));

        long remainingSeconds = Math.max(0, Duration.between(issuedAt, old.expiresAt()).toSeconds());
        return new Session(accessToken, accessTtl.toSeconds(), opaque, remainingSeconds);
    }

    private static UUID uuidOrNull(String value) {
        try {
            return value == null ? null : UUID.fromString(value);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    public record Session(String accessToken, long accessTokenExpiresInSeconds,
                          String refreshToken, long refreshTokenExpiresInSeconds) {
    }
}