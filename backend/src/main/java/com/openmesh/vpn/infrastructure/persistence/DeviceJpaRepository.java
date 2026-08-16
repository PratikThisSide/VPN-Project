package com.openmesh.vpn.infrastructure.persistence;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface DeviceJpaRepository extends JpaRepository<DeviceEntity, UUID> {

    List<DeviceEntity> findByUserIdOrderByCreatedAtDesc(UUID userId);

    Optional<DeviceEntity> findByIdAndUserId(UUID deviceId, UUID userId);

    Optional<DeviceEntity> findByPublicKey(String publicKey);
}