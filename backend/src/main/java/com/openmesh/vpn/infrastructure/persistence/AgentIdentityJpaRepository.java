package com.openmesh.vpn.infrastructure.persistence;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AgentIdentityJpaRepository extends JpaRepository<AgentIdentityEntity, UUID> {

    Optional<AgentIdentityEntity> findByTokenHash(String tokenHash);

    List<AgentIdentityEntity> findByNodeIdOrderByCreatedAtDesc(UUID nodeId);
}