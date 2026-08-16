package com.openmesh.vpn.infrastructure.persistence;

import com.openmesh.vpn.application.ports.UserRepositoryPort;
import com.openmesh.vpn.domain.user.Email;
import com.openmesh.vpn.domain.user.PasswordHash;
import com.openmesh.vpn.domain.user.Role;
import com.openmesh.vpn.domain.user.UserAccount;
import com.openmesh.vpn.domain.user.UserId;
import com.openmesh.vpn.domain.user.UserStatus;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Component
public class UserRepositoryAdapter implements UserRepositoryPort {

    private final UserJpaRepository repository;

    public UserRepositoryAdapter(UserJpaRepository repository) {
        this.repository = repository;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<UserAccount> findByEmail(Email email) {
        return repository.findByEmail(email.value()).map(this::toAccount);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<UserAccount> findById(UserId id) {
        return repository.findById(id.value()).map(this::toAccount);
    }

    @Override
    @Transactional
    public UserAccount save(UserAccount user) {
        repository.save(toEntity(user));
        return user;
    }

    @Override
    @Transactional
    public void delete(UserId userId) {
        repository.deleteById(userId.value());
    }

    @Override
    @Transactional(readOnly = true)
    public long countActiveUsers() {
        return repository.countByStatus(UserStatus.ACTIVE.name());
    }

    @Override
    @Transactional
    public void addRole(UserId userId, Role role) {
        repository.findById(userId.value()).ifPresent(entity -> {
            RoleEntity roleEntity = new RoleEntity();
            roleEntity.setId(role.name());
            entity.getRoles().add(roleEntity);
            repository.save(entity);
        });
    }

    private UserEntity toEntity(UserAccount u) {
        UserEntity e = new UserEntity();
        e.setId(u.id().value());
        e.setEmail(u.email().value());
        e.setPasswordHash(u.passwordHash().value());
        e.setDisplayName(u.displayName());
        e.setEmailVerifiedAt(u.emailVerifiedAt());
        e.setStatus(u.status().name());
        e.setTelemetryEnabled(u.telemetryEnabled());
        e.setLastLoginAt(u.lastLoginAt());
        e.setCreatedAt(u.createdAt());
        e.setUpdatedAt(u.updatedAt());
        if (u.roles() != null) {
            Set<RoleEntity> roles = u.roles().stream().map(role -> {
                RoleEntity re = new RoleEntity();
                re.setId(role.name());
                return re;
            }).collect(Collectors.toSet());
            e.setRoles(roles);
        }
        return e;
    }

    private UserAccount toAccount(UserEntity e) {
        Set<Role> roles = e.getRoles().stream()
                .map(r -> Role.valueOf(r.getId()))
                .collect(Collectors.toSet());
        return new UserAccount(
                new UserId(e.getId()),
                new Email(e.getEmail()),
                e.getDisplayName(),
                new PasswordHash(e.getPasswordHash()),
                e.getEmailVerifiedAt(),
                UserStatus.valueOf(e.getStatus()),
                e.isTelemetryEnabled(),
                e.getLastLoginAt(),
                e.getCreatedAt(),
                e.getUpdatedAt(),
                roles);
    }
}