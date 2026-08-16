package com.openmesh.vpn.application.auth;

import com.openmesh.vpn.application.audit.AuditEvent;
import com.openmesh.vpn.application.ports.AuditPort;
import com.openmesh.vpn.application.ports.EmailSenderPort;
import com.openmesh.vpn.application.ports.OneTimeTokenStorePort;
import com.openmesh.vpn.application.ports.PasswordEncoderPort;
import com.openmesh.vpn.application.ports.RefreshTokenStorePort;
import com.openmesh.vpn.application.ports.UserRepositoryPort;
import com.openmesh.vpn.domain.common.DomainErrorCode;
import com.openmesh.vpn.domain.common.DomainException;
import com.openmesh.vpn.domain.common.TimeSource;
import com.openmesh.vpn.domain.user.Email;
import com.openmesh.vpn.domain.user.PasswordPolicy;
import com.openmesh.vpn.domain.user.UserAccount;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.util.Map;

@Service
public class PasswordResetService {

    private static final Duration RESET_TOKEN_TTL = Duration.ofHours(1);

    private final UserRepositoryPort users;
    private final PasswordEncoderPort passwordEncoder;
    private final OneTimeTokenStorePort oneTimeTokens;
    private final EmailSenderPort emailSender;
    private final RefreshTokenStorePort refreshTokens;
    private final AuditPort audit;
    private final TimeSource timeSource;

    public PasswordResetService(UserRepositoryPort users, PasswordEncoderPort passwordEncoder,
                                OneTimeTokenStorePort oneTimeTokens, EmailSenderPort emailSender,
                                RefreshTokenStorePort refreshTokens, AuditPort audit,
                                TimeSource timeSource) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.oneTimeTokens = oneTimeTokens;
        this.emailSender = emailSender;
        this.refreshTokens = refreshTokens;
        this.audit = audit;
        this.timeSource = timeSource;
    }

    @Transactional
    public void requestReset(String rawEmail, AuthRequestContext ctx) {
        Email email;
        try {
            email = new Email(rawEmail);
        } catch (DomainException e) {
            return;
        }
        users.findByEmail(email).ifPresent(user -> {
            String rawToken = TokenFactory.opaqueToken();
            oneTimeTokens.save("password_reset", TokenFactory.sha256Hex(rawToken), user.id(),
                    timeSource.now().plus(RESET_TOKEN_TTL));
            emailSender.sendPasswordReset(email, rawToken);
        });
        audit.record(new AuditEvent(null, null, "PASSWORD_RESET_REQUEST", "USER", null,
                ctx.ipAddress(), ctx.userAgent(), AuditEvent.Outcome.SUCCESS,
                Map.of("email", email.value()), timeSource.now()));
    }

    @Transactional
    public void reset(String rawToken, String newPassword, AuthRequestContext ctx) {
        PasswordPolicy.DEFAULT.validate(newPassword);
        var maybeToken = oneTimeTokens.findAndConsume("password_reset",
                TokenFactory.sha256Hex(rawToken), timeSource.now());
        if (maybeToken.isEmpty()) {
            throw new DomainException(DomainErrorCode.VALIDATION_FAILED, "Invalid or expired reset token");
        }
        UserAccount user = users.findById(maybeToken.get().userId())
                .orElseThrow(() -> new DomainException(DomainErrorCode.RESOURCE_NOT_FOUND, "User not found"));
        users.save(user.withPassword(passwordEncoder.encode(newPassword)));
        refreshTokens.revokeAllForUser(user.id());
        audit.record(new AuditEvent(user.id().value(), "USER", "PASSWORD_RESET", "USER",
                user.id().value(), ctx.ipAddress(), ctx.userAgent(),
                AuditEvent.Outcome.SUCCESS, Map.of(), timeSource.now()));
    }

    public record RequestResetRequest(String email) {
    }

    public record ResetRequest(String token, String newPassword) {
    }
}