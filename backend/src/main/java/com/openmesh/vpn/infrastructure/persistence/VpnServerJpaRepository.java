package com.openmesh.vpn.infrastructure.persistence;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface VpnServerJpaRepository extends JpaRepository<VpnServerEntity, UUID> {

    Optional<VpnServerEntity> findByEndpoint(String endpoint);

    List<VpnServerEntity> findByStatusOrderByCreatedAtDesc(String status);

    List<VpnServerEntity> findAllByOrderByCreatedAtDesc();
}