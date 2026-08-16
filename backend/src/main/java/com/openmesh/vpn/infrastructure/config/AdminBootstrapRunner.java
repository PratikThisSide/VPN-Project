package com.openmesh.vpn.infrastructure.config;

import com.openmesh.vpn.application.audit.AuditEvent;
import com.openmesh.vpn.application.ports.AuditPort;
import com.openmesh.vpn.application.ports.PasswordEncoderPort;
import com.openmesh.vpn.application.ports.UserRepositoryPort;
import com.openmesh.vpn.domain.common.TimeSource;
import com.openmesh.vpn.domain.user.Email;
import com.openmesh.vpn.domain.user.PasswordPolicy;
import com.openmesh.vpn.domain.user.Role;
import com.openmesh.vpn.domain.user.UserAccount;
import com.openmesh.vpn.domain.user.UserId;
import com.openmesh.vpn.domain.user.UserStatus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

import java.util.EnumSet;
import java.util.Map;

@Component
public class AdminBootstrapRunner implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(AdminBootstrapRunner.class);

    private final UserRepositoryPort users;
    private final PasswordEncoderPort passwordEncoder;
    private final AuditPort audit;
    private final TimeSource timeSource;
    private final String adminEmail;
    private final String adminPassword;

    public AdminBootstrapRunner(UserRepositoryPort users, PasswordEncoderPort passwordEncoder,
                                AuditPort audit, TimeSource timeSource,
                                @Value("${openmesh.admin.bootstrap-email}") String adminEmail,
                                @Value("${openmesh.admin.bootstrap-password}") String adminPassword) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.audit = audit;
        this.timeSource = timeSource;
        this.adminEmail = adminEmail;
        this.adminPassword = adminPassword;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (adminEmail == null || adminEmail.isBlank()
                || adminPassword == null || adminPassword.isBlank()) {
            return;
        }
        var email = new Email(adminEmail.trim());
        PasswordPolicy.DEFAULT.validate(adminPassword);
        if (users.findByEmail(email).isPresent()) {
            log.info("admin bootstrap: user {} already exists, ensuring ADMIN role", email);
            users.findByEmail(email).ifPresent(u -> users.addRole(u.id(), Role.ADMIN));
            return;
        }
        UserAccount admin = new UserAccount(UserId.random(), email, "Administrator",
                passwordEncoder.encode(adminPassword), timeSource.now(), UserStatus.ACTIVE,
                false, null, timeSource.nowLocal(), timeSource.nowLocal(),
                EnumSet.of(Role.USER, Role.ADMIN));
        users.save(admin);
        audit.record(new AuditEvent(admin.id().value(), "ADMIN", "ADMIN_BOOTSTRAP", "USER",
                admin.id().value(), null, null, AuditEvent.Outcome.SUCCESS,
                Map.of("email", email.value()), timeSource.now()));
        log.info("admin bootstrap: created ADMIN user {}", email);
    }
}