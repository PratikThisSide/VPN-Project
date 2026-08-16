package com.openmesh.vpn.application.agents;

import com.openmesh.vpn.application.audit.AuditEvent;
import com.openmesh.vpn.application.auth.TokenFactory;
import com.openmesh.vpn.application.ports.AgentIdentityRepositoryPort;
import com.openmesh.vpn.application.ports.AuditPort;
import com.openmesh.vpn.application.ports.NodeRepositoryPort;
import com.openmesh.vpn.domain.agent.AgentId;
import com.openmesh.vpn.domain.agent.AgentIdentity;
import com.openmesh.vpn.domain.common.DomainErrorCode;
import com.openmesh.vpn.domain.common.DomainException;
import com.openmesh.vpn.domain.common.TimeSource;
import com.openmesh.vpn.domain.node.NodeId;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;
import java.util.UUID;

@Service
public class AgentHeartbeatService {

    private final AgentIdentityRepositoryPort agentIdentities;
    private final NodeRepositoryPort nodes;
    private final AuditPort audit;
    private final TimeSource timeSource;
    private final MeterRegistry meters;

    public AgentHeartbeatService(AgentIdentityRepositoryPort agentIdentities,
                                 NodeRepositoryPort nodes, AuditPort audit,
                                 TimeSource timeSource, MeterRegistry meters) {
        this.agentIdentities = agentIdentities;
        this.nodes = nodes;
        this.audit = audit;
        this.timeSource = timeSource;
        this.meters = meters;
    }

    @Transactional
    public void heartbeat(String rawCredential, NodeId nodeId) {
        String hash = TokenFactory.sha256Hex(rawCredential);
        var maybeIdentity = agentIdentities.findByTokenHash(hash);

        if (maybeIdentity.isEmpty()) {
            authFailure("invalid_credential", nodeId, "Unknown agent credential");
        }
        AgentIdentity identity = maybeIdentity.get();

        if (!identity.isActive()) {
            authFailure("revoked", nodeId, "Agent credential revoked");
        }
        if (!identity.nodeId().equals(nodeId)) {
            authFailure("node_mismatch", nodeId, "Agent credential does not belong to this node");
        }

        var now = timeSource.now();
        agentIdentities.save(identity.markSeen(now));

        var node = nodes.findById(nodeId)
                .orElseThrow(() -> new DomainException(DomainErrorCode.UNAUTHORIZED,
                        "Node unavailable"));
        var before = node.status();
        var updated = nodes.save(node.markHeartbeat(now));
        meters.counter("agent.heartbeat", "outcome", "success").increment();

        if (before != updated.status() && updated.lastHeartbeatAt() != null) {
            audit.record(new AuditEvent(null, "AGENT", "AGENT_HEARTBEAT", "NODE",
                    updated.id().value(), null, null, AuditEvent.Outcome.SUCCESS,
                    Map.of("fromState", before.name(), "toState", updated.status().name()),
                    now));
        }
    }

    private void authFailure(String reason, NodeId nodeId, String detail) {
        audit.record(new AuditEvent(null, "AGENT", "AGENT_AUTH_FAILURE", "AGENT",
                null, null, null, AuditEvent.Outcome.FAILURE,
                Map.of("reason", reason, "nodeId", nodeId.value().toString()), timeSource.now()));
        meters.counter("agent.auth.failure", "reason", reason).increment();
        throw new DomainException(DomainErrorCode.UNAUTHORIZED, detail);
    }
}