package com.openmesh.vpn.infrastructure.persistence;

import com.openmesh.vpn.application.auth.RefreshTokenData;
import com.openmesh.vpn.application.ports.RefreshTokenStorePort;
import com.openmesh.vpn.domain.user.UserId;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

@Component
public class RefreshTokenStoreAdapter implements RefreshTokenStorePort {

    private final RefreshTokenJpaRepository repository;

    public RefreshTokenStoreAdapter(RefreshTokenJpaRepository repository) {
        this.repository = repository;
    }

    @Override
    @Transactional
    public void save(RefreshTokenData token) {
        repository.save(toEntity(token));
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<RefreshTokenData> findByHash(String tokenHash) {
        return repository.findByTokenHash(tokenHash).map(this::toData);
    }

    @Override
    @Transactional
    public void revoke(RefreshTokenData token) {
        repository.findById(UUID.fromString(token.id()))
                .ifPresent(entity -> {
                    entity.setRevokedAt(Instant.now());
                    if (token.replacedById() != null) {
                        entity.setReplacedBy(UUID.fromString(token.replacedById()));
                    }
                    repository.save(entity);
                });
    }

    @Override
    @Transactional
    public void revokeFamily(String familyId) {
        repository.findByFamilyId(UUID.fromString(familyId)).forEach(entity -> entity.setRevokedAt(Instant.now()));
    }

    @Override
    @Transactional
    public void revokeAllForUser(UserId userId) {
        repository.findByUserId(userId.value()).forEach(entity -> entity.setRevokedAt(Instant.now()));
    }

    @Override
    @Transactional
    public void deleteExpired() {
        repository.deleteByExpiresAtBefore(Instant.now());
    }

    private RefreshTokenEntity toEntity(RefreshTokenData t) {
        RefreshTokenEntity e = new RefreshTokenEntity();
        e.setId(UUID.fromString(t.id()));
        e.setUserId(t.userId().value());
        e.setTokenHash(t.tokenHash());
        e.setFamilyId(UUID.fromString(t.familyId()));
        e.setExpiresAt(t.expiresAt());
        e.setRevokedAt(t.revokedAt());
        e.setReplacedBy(t.replacedById() == null ? null : UUID.fromString(t.replacedById()));
        e.setIpAddress(t.ipAddress());
        e.setUserAgent(t.userAgent());
        e.setCreatedAt(t.createdAt());
        return e;
    }

    private RefreshTokenData toData(RefreshTokenEntity e) {
        return new RefreshTokenData(e.getId().toString(), new UserId(e.getUserId()),
                e.getTokenHash(), e.getFamilyId().toString(), e.getExpiresAt(), e.getRevokedAt(),
                e.getReplacedBy() == null ? null : e.getReplacedBy().toString(),
                e.getIpAddress(), e.getUserAgent(), e.getCreatedAt());
    }
}