package com.openmesh.vpn.application.agents;

import com.openmesh.vpn.application.audit.AuditEvent;
import com.openmesh.vpn.application.auth.TokenFactory;
import com.openmesh.vpn.application.ports.AgentIdentityRepositoryPort;
import com.openmesh.vpn.application.ports.AuditPort;
import com.openmesh.vpn.application.ports.NodeRepositoryPort;
import com.openmesh.vpn.domain.agent.AgentId;
import com.openmesh.vpn.domain.agent.AgentIdentity;
import com.openmesh.vpn.domain.agent.AgentStatus;
import com.openmesh.vpn.domain.common.DomainErrorCode;
import com.openmesh.vpn.domain.common.DomainException;
import com.openmesh.vpn.domain.common.TimeSource;
import com.openmesh.vpn.domain.node.NodeId;
import com.openmesh.vpn.domain.user.UserId;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class AgentService {

    private final AgentIdentityRepositoryPort agentIdentities;
    private final NodeRepositoryPort nodes;
    private final AuditPort audit;
    private final TimeSource timeSource;
    private final MeterRegistry meters;

    public AgentService(AgentIdentityRepositoryPort agentIdentities, NodeRepositoryPort nodes,
                        AuditPort audit, TimeSource timeSource, MeterRegistry meters) {
        this.agentIdentities = agentIdentities;
        this.nodes = nodes;
        this.audit = audit;
        this.timeSource = timeSource;
        this.meters = meters;
    }

    /**
     * Issues a new agent credential. The raw credential is returned exactly once;
     * only its SHA-256 hash is persisted.
     */
    @Transactional
    public AgentCredentials register(NodeId nodeId) {
        nodes.findById(nodeId)
                .orElseThrow(() -> new DomainException(DomainErrorCode.RESOURCE_NOT_FOUND,
                        "Node not found"));
        String credential = TokenFactory.opaqueToken();
        AgentIdentity identity = new AgentIdentity(AgentId.random(), nodeId,
                TokenFactory.sha256Hex(credential), AgentStatus.ACTIVE, null,
                timeSource.now(), null);
        AgentIdentity saved = agentIdentities.save(identity);
        audit.record(new AuditEvent(null, "ADMIN", "AGENT_CREATED", "AGENT",
                saved.id().value(), null, null, AuditEvent.Outcome.SUCCESS,
                Map.of("nodeId", nodeId.value().toString()), timeSource.now()));
        return new AgentCredentials(saved.id(), credential);
    }

    @Transactional(readOnly = true)
    public List<AgentIdentity> listByNode(NodeId nodeId) {
        nodes.findById(nodeId)
                .orElseThrow(() -> new DomainException(DomainErrorCode.RESOURCE_NOT_FOUND,
                        "Node not found"));
        return agentIdentities.findByNodeId(nodeId);
    }

    @Transactional
    public AgentIdentity revoke(UserId admin, AgentId agentId) {
        AgentIdentity identity = agentIdentities.findById(agentId)
                .orElseThrow(() -> new DomainException(DomainErrorCode.RESOURCE_NOT_FOUND,
                        "Agent identity not found"));
        AgentIdentity revoked = agentIdentities.save(identity.revoke(timeSource.now()));
        audit.record(new AuditEvent(admin.value(), "ADMIN", "AGENT_REVOKED", "AGENT",
                revoked.id().value(), null, null, AuditEvent.Outcome.SUCCESS,
                Map.of("nodeId", revoked.nodeId().value().toString()), timeSource.now()));
        return revoked;
    }

    public record AgentCredentials(AgentId agentId, String credential) {
    }
}