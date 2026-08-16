package com.openmesh.vpn.application.ports;

import com.openmesh.vpn.domain.agent.AgentId;
import com.openmesh.vpn.domain.agent.AgentIdentity;
import com.openmesh.vpn.domain.node.NodeId;

import java.util.List;
import java.util.Optional;

public interface AgentIdentityRepositoryPort {

    AgentIdentity save(AgentIdentity identity);

    Optional<AgentIdentity> findById(AgentId agentId);

    Optional<AgentIdentity> findByTokenHash(String tokenHash);

    List<AgentIdentity> findByNodeId(NodeId nodeId);
}