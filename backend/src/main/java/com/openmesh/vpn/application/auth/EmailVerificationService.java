package com.openmesh.vpn.application.auth;

import com.openmesh.vpn.application.audit.AuditEvent;
import com.openmesh.vpn.application.ports.AuditPort;
import com.openmesh.vpn.application.ports.OneTimeTokenStorePort;
import com.openmesh.vpn.application.ports.UserRepositoryPort;
import com.openmesh.vpn.domain.common.DomainErrorCode;
import com.openmesh.vpn.domain.common.DomainException;
import com.openmesh.vpn.domain.common.TimeSource;
import com.openmesh.vpn.domain.user.UserId;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;

@Service
public class EmailVerificationService {

    private final OneTimeTokenStorePort oneTimeTokens;
    private final UserRepositoryPort users;
    private final AuditPort audit;
    private final TimeSource timeSource;

    public EmailVerificationService(OneTimeTokenStorePort oneTimeTokens,
                                    UserRepositoryPort users, AuditPort audit,
                                    TimeSource timeSource) {
        this.oneTimeTokens = oneTimeTokens;
        this.users = users;
        this.audit = audit;
        this.timeSource = timeSource;
    }

    @Transactional
    public void verify(String rawToken, AuthRequestContext ctx) {
        var maybeToken = oneTimeTokens.findAndConsume("email",
                TokenFactory.sha256Hex(rawToken), timeSource.now());
        if (maybeToken.isEmpty()) {
            throw new DomainException(DomainErrorCode.VALIDATION_FAILED, "Invalid or expired verification token");
        }
        UserId userId = maybeToken.get().userId();
        users.findById(userId).ifPresent(user ->
                users.save(user.withEmailVerified(timeSource.now())));
        audit.record(new AuditEvent(userId.value(), "USER", "EMAIL_VERIFY", "USER",
                userId.value(), ctx.ipAddress(), ctx.userAgent(),
                AuditEvent.Outcome.SUCCESS, Map.of(), timeSource.now()));
    }
}