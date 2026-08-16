package com.openmesh.vpn.application.auth;

import com.openmesh.vpn.application.audit.AuditEvent;
import com.openmesh.vpn.application.ports.AuditPort;
import com.openmesh.vpn.application.ports.EmailSenderPort;
import com.openmesh.vpn.application.ports.OneTimeTokenStorePort;
import com.openmesh.vpn.application.ports.PasswordEncoderPort;
import com.openmesh.vpn.application.ports.UserRepositoryPort;
import com.openmesh.vpn.domain.common.DomainErrorCode;
import com.openmesh.vpn.domain.common.DomainException;
import com.openmesh.vpn.domain.common.TimeSource;
import com.openmesh.vpn.domain.user.Email;
import com.openmesh.vpn.domain.user.PasswordHash;
import com.openmesh.vpn.domain.user.PasswordPolicy;
import com.openmesh.vpn.domain.user.Role;
import com.openmesh.vpn.domain.user.UserAccount;
import com.openmesh.vpn.domain.user.UserId;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.util.EnumSet;

@Service
public class RegisterUserService {

    private static final Duration VERIFICATION_TOKEN_TTL = Duration.ofHours(24);

    private final UserRepositoryPort users;
    private final PasswordEncoderPort passwordEncoder;
    private final OneTimeTokenStorePort oneTimeTokens;
    private final EmailSenderPort emailSender;
    private final AuditPort audit;
    private final TimeSource timeSource;

    public RegisterUserService(UserRepositoryPort users, PasswordEncoderPort passwordEncoder,
                               OneTimeTokenStorePort oneTimeTokens, EmailSenderPort emailSender,
                               AuditPort audit, TimeSource timeSource) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.oneTimeTokens = oneTimeTokens;
        this.emailSender = emailSender;
        this.audit = audit;
        this.timeSource = timeSource;
    }

    @Transactional
    public RegisterOutcome register(RegisterRequest request, AuthRequestContext ctx) {
        Email email = new Email(request.email());
        PasswordPolicy.DEFAULT.validate(request.password());

        if (users.findByEmail(email).isPresent()) {
            throw new DomainException(DomainErrorCode.RESOURCE_CONFLICT, "Email already registered");
        }

        PasswordHash hash = passwordEncoder.encode(request.password());
        UserAccount user = new UserAccount(
                UserId.random(), email, request.displayName(), hash, null,
                com.openmesh.vpn.domain.user.UserStatus.ACTIVE, true,
                null, timeSource.nowLocal(), timeSource.nowLocal(),
                EnumSet.of(Role.USER));

        users.save(user);

        String rawToken = TokenFactory.opaqueToken();
        oneTimeTokens.save("email", TokenFactory.sha256Hex(rawToken), user.id(),
                timeSource.now().plus(VERIFICATION_TOKEN_TTL));
        emailSender.sendEmailVerification(email, rawToken);

        audit.record(new AuditEvent(actorId(user, ctx), "USER", "USER_REGISTER", "USER",
                user.id().value(), ctx.ipAddress(), ctx.userAgent(),
                AuditEvent.Outcome.SUCCESS, java.util.Map.of("displayName", request.displayName()),
                timeSource.now()));

        return new RegisterOutcome(user.id(), email, user.displayName(), user.isEmailVerified());
    }

    private static java.util.UUID actorId(UserAccount user, AuthRequestContext ctx) {
        return ctx.ipAddress() == null ? user.id().value() : user.id().value();
    }

    public record RegisterRequest(String email, String password, String displayName) {
    }

    public record RegisterOutcome(UserId userId, Email email, String displayName, boolean emailVerified) {
    }
}