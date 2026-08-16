package com.openmesh.vpn.infrastructure.persistence;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface PasswordResetTokenJpaRepository extends JpaRepository<PasswordResetTokenEntity, UUID> {

    Optional<PasswordResetTokenEntity> findByTokenHashAndConsumedAtIsNull(String tokenHash);

    @Modifying
    @Query("update PasswordResetTokenEntity t set t.consumedAt = :at where t.id = :id")
    void markConsumed(@Param("id") UUID id, @Param("at") Instant at);
}