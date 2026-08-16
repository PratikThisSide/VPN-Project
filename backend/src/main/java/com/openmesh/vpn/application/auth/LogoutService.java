package com.openmesh.vpn.application.auth;

import com.openmesh.vpn.application.audit.AuditEvent;
import com.openmesh.vpn.application.ports.JwtTokenServicePort;
import com.openmesh.vpn.application.ports.RefreshTokenStorePort;
import com.openmesh.vpn.application.ports.UserRepositoryPort;
import com.openmesh.vpn.domain.common.DomainErrorCode;
import com.openmesh.vpn.domain.common.DomainException;
import com.openmesh.vpn.domain.common.TimeSource;
import com.openmesh.vpn.domain.user.UserId;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class LogoutService {

    private final RefreshTokenStorePort refreshTokens;
    private final JwtTokenServicePort jwtTokens;
    private final UserRepositoryPort users;
    private final com.openmesh.vpn.application.ports.AuditPort audit;
    private final TimeSource timeSource;

    public LogoutService(RefreshTokenStorePort refreshTokens, JwtTokenServicePort jwtTokens,
                         UserRepositoryPort users,
                         com.openmesh.vpn.application.ports.AuditPort audit,
                         TimeSource timeSource) {
        this.refreshTokens = refreshTokens;
        this.jwtTokens = jwtTokens;
        this.users = users;
        this.audit = audit;
        this.timeSource = timeSource;
    }

    @Transactional
    public void logout(UserId userId, String opaqueRefreshToken, String accessJti,
                       AuthRequestContext ctx) {
        if (opaqueRefreshToken != null && !opaqueRefreshToken.isBlank()) {
            refreshTokens.findByHash(TokenFactory.sha256Hex(opaqueRefreshToken))
                    .ifPresent(refreshTokens::revoke);
        }
        if (accessJti != null) {
            jwtTokens.blacklistJti(accessJti, java.time.Duration.ofMinutes(15));
        }
        audit.record(new AuditEvent(userId.value(), "USER", "USER_LOGOUT", "USER",
                userId.value(), ctx.ipAddress(), ctx.userAgent(),
                AuditEvent.Outcome.SUCCESS, java.util.Map.of(), timeSource.now()));
    }
}