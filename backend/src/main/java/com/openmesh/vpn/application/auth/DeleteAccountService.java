package com.openmesh.vpn.application.auth;

import com.openmesh.vpn.application.audit.AuditEvent;
import com.openmesh.vpn.application.ports.AuditPort;
import com.openmesh.vpn.application.ports.PasswordEncoderPort;
import com.openmesh.vpn.application.ports.UserRepositoryPort;
import com.openmesh.vpn.domain.common.DomainErrorCode;
import com.openmesh.vpn.domain.common.DomainException;
import com.openmesh.vpn.domain.common.TimeSource;
import com.openmesh.vpn.domain.user.UserId;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;

@Service
public class DeleteAccountService {

    private final UserRepositoryPort users;
    private final PasswordEncoderPort passwordEncoder;
    private final AuditPort audit;
    private final TimeSource timeSource;

    public DeleteAccountService(UserRepositoryPort users, PasswordEncoderPort passwordEncoder,
                                AuditPort audit, TimeSource timeSource) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.audit = audit;
        this.timeSource = timeSource;
    }

    @Transactional
    public void delete(UserId userId, String password, AuthRequestContext ctx) {
        var user = users.findById(userId)
                .orElseThrow(() -> new DomainException(DomainErrorCode.RESOURCE_NOT_FOUND, "User not found"));
        if (!passwordEncoder.matches(password, user.passwordHash())) {
            audit.record(new AuditEvent(userId.value(), "USER", "ACCOUNT_DELETE", "USER",
                    userId.value(), ctx.ipAddress(), ctx.userAgent(),
                    AuditEvent.Outcome.FAILURE, Map.of("reason", "invalid_password"), timeSource.now()));
            throw new DomainException(DomainErrorCode.UNAUTHORIZED, "Invalid password");
        }
        users.delete(userId);
        audit.record(new AuditEvent(userId.value(), "USER", "ACCOUNT_DELETE", "USER",
                userId.value(), ctx.ipAddress(), ctx.userAgent(),
                AuditEvent.Outcome.SUCCESS, Map.of(), timeSource.now()));
    }

    public record DeleteRequest(String password) {
    }
}