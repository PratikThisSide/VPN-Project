package com.openmesh.vpn.infrastructure.persistence;

import com.openmesh.vpn.application.ports.AgentIdentityRepositoryPort;
import com.openmesh.vpn.domain.agent.AgentId;
import com.openmesh.vpn.domain.agent.AgentIdentity;
import com.openmesh.vpn.domain.agent.AgentStatus;
import com.openmesh.vpn.domain.node.NodeId;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

@Component
public class AgentIdentityStoreAdapter implements AgentIdentityRepositoryPort {

    private final AgentIdentityJpaRepository repository;

    public AgentIdentityStoreAdapter(AgentIdentityJpaRepository repository) {
        this.repository = repository;
    }

    @Override
    @Transactional
    public AgentIdentity save(AgentIdentity identity) {
        AgentIdentityEntity entity = new AgentIdentityEntity(identity.id().value(),
                identity.nodeId().value(), identity.tokenHash(), identity.status().name(),
                identity.lastSeenAt(), identity.createdAt(), identity.revokedAt());
        return toDomain(repository.save(entity));
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<AgentIdentity> findById(AgentId agentId) {
        return repository.findById(agentId.value()).map(this::toDomain);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<AgentIdentity> findByTokenHash(String tokenHash) {
        return repository.findByTokenHash(tokenHash).map(this::toDomain);
    }

    @Override
    @Transactional(readOnly = true)
    public List<AgentIdentity> findByNodeId(NodeId nodeId) {
        return repository.findByNodeIdOrderByCreatedAtDesc(nodeId.value())
                .stream().map(this::toDomain).toList();
    }

    private AgentIdentity toDomain(AgentIdentityEntity e) {
        return new AgentIdentity(AgentId.from(e.getId()), NodeId.from(e.getNodeId()),
                e.getTokenHash(), AgentStatus.valueOf(e.getStatus()), e.getLastSeenAt(),
                e.getCreatedAt(), e.getRevokedAt());
    }
}