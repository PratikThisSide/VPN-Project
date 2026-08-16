package com.openmesh.vpn.application.auth;

import com.openmesh.vpn.application.audit.AuditEvent;
import com.openmesh.vpn.application.ports.AuditPort;
import com.openmesh.vpn.application.ports.JwtTokenServicePort;
import com.openmesh.vpn.application.ports.PasswordEncoderPort;
import com.openmesh.vpn.application.ports.RefreshTokenStorePort;
import com.openmesh.vpn.application.ports.UserRepositoryPort;
import com.openmesh.vpn.domain.common.DomainErrorCode;
import com.openmesh.vpn.domain.common.DomainException;
import com.openmesh.vpn.domain.common.TimeSource;
import com.openmesh.vpn.domain.user.Email;
import com.openmesh.vpn.domain.user.UserAccount;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.util.Map;
import java.util.UUID;

@Service
public class LoginUserService {

    private final UserRepositoryPort users;
    private final PasswordEncoderPort passwordEncoder;
    private final JwtTokenServicePort jwtTokens;
    private final RefreshTokenStorePort refreshTokens;
    private final AuditPort audit;
    private final TimeSource timeSource;
    private final Duration accessTtl;
    private final Duration refreshTtl;

    public LoginUserService(UserRepositoryPort users, PasswordEncoderPort passwordEncoder,
                            JwtTokenServicePort jwtTokens, RefreshTokenStorePort refreshTokens,
                            AuditPort audit, TimeSource timeSource,
                            @Value("${openmesh.auth.access-token-ttl}") Duration accessTtl,
                            @Value("${openmesh.auth.refresh-token-ttl}") Duration refreshTtl) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.jwtTokens = jwtTokens;
        this.refreshTokens = refreshTokens;
        this.audit = audit;
        this.timeSource = timeSource;
        this.accessTtl = accessTtl;
        this.refreshTtl = refreshTtl;
    }

    @Transactional
    public Session login(LoginRequest request, AuthRequestContext ctx) {
        var maybeUser = users.findByEmail(new Email(request.email()));
        if (maybeUser.isEmpty() || !maybeUser.get().isActive()
                || !passwordEncoder.matches(request.password(), maybeUser.get().passwordHash())) {
            audit.record(new AuditEvent(null, null, "USER_LOGIN", "USER", null,
                    ctx.ipAddress(), ctx.userAgent(), AuditEvent.Outcome.FAILURE,
                    Map.of("reason", "invalid_credentials"), timeSource.now()));
            throw new DomainException(DomainErrorCode.UNAUTHORIZED, "Invalid email or password");
        }

        UserAccount user = maybeUser.get();
        var issuedAt = timeSource.now();
        String accessToken = jwtTokens.issueAccessToken(user, issuedAt, accessTtl);
        String opaque = TokenFactory.opaqueToken();
        String familyId = UUID.randomUUID().toString();
        refreshTokens.save(new RefreshTokenData(
                UUID.randomUUID().toString(), user.id(), TokenFactory.sha256Hex(opaque), familyId,
                issuedAt.plus(refreshTtl), null, null, ctx.ipAddress(), ctx.userAgent(), issuedAt));

        users.save(user.withLastLogin(issuedAt));

        audit.record(new AuditEvent(user.id().value(), "USER", "USER_LOGIN", "USER",
                user.id().value(), ctx.ipAddress(), ctx.userAgent(),
                AuditEvent.Outcome.SUCCESS, Map.of(), timeSource.now()));

        return new Session(accessToken, accessTtl.toSeconds(), opaque,
                refreshTtl.toSeconds(), user);
    }

    public record LoginRequest(String email, String password) {
    }

    public record Session(String accessToken, long accessTokenExpiresInSeconds,
                          String refreshToken, long refreshTokenExpiresInSeconds,
                          UserAccount user) {
    }
}