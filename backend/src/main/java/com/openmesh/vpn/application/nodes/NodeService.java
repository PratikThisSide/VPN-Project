package com.openmesh.vpn.application.nodes;

import com.openmesh.vpn.application.audit.AuditEvent;
import com.openmesh.vpn.application.ports.AuditPort;
import com.openmesh.vpn.application.ports.NodeRepositoryPort;
import com.openmesh.vpn.domain.common.DomainErrorCode;
import com.openmesh.vpn.domain.common.DomainException;
import com.openmesh.vpn.domain.common.TimeSource;
import com.openmesh.vpn.domain.node.NodeId;
import com.openmesh.vpn.domain.node.NodeStatus;
import com.openmesh.vpn.domain.node.VpnNode;
import com.openmesh.vpn.domain.user.UserId;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class NodeService {

    private static final String RESOURCE_TYPE_NODE = "NODE";

    private final NodeRepositoryPort nodes;
    private final AuditPort audit;
    private final TimeSource timeSource;
    private final MeterRegistry meters;

    public NodeService(NodeRepositoryPort nodes, AuditPort audit,
                       TimeSource timeSource, MeterRegistry meters) {
        this.nodes = nodes;
        this.audit = audit;
        this.timeSource = timeSource;
        this.meters = meters;
    }

    @Transactional
    public VpnNode create(UserId admin, NodeRequests.NewNode request) {
        if (nodes.findByEndpoint(request.endpoint()).isPresent()) {
            throw new DomainException(DomainErrorCode.RESOURCE_CONFLICT,
                    "A node with this endpoint already exists");
        }
        var now = timeSource.now();
        VpnNode node = new VpnNode(NodeId.random(), request.name(), request.countryCode(),
                request.region(), request.city(), request.provider(), request.publicIp(),
                request.endpoint(), request.publicKey(), request.interfaceName(),
                request.subnetCidr(), request.dnsServers(), NodeStatus.PROVISIONING,
                request.capacityMaxPeers(), null, now, now);
        VpnNode saved = nodes.save(node);
        audit.record(new AuditEvent(admin.value(), "ADMIN", "NODE_CREATED", RESOURCE_TYPE_NODE,
                saved.id().value(), null, null, AuditEvent.Outcome.SUCCESS,
                Map.of(), timeSource.now()));
        meters.counter("node.creation").increment();
        return saved;
    }

    @Transactional(readOnly = true)
    public List<VpnNode> list() {
        return nodes.findAll();
    }

    @Transactional(readOnly = true)
    public VpnNode get(NodeId nodeId) {
        return nodes.findById(nodeId)
                .orElseThrow(() -> new DomainException(DomainErrorCode.RESOURCE_NOT_FOUND,
                        "Node not found"));
    }

    @Transactional
    public VpnNode update(UserId admin, NodeId nodeId, NodeRequests.UpdateNode request) {
        VpnNode node = get(nodeId);
        if (request.endpoint() != null && !request.endpoint().equals(node.endpoint())) {
            nodes.findByEndpoint(request.endpoint()).ifPresent(other -> {
                throw new DomainException(DomainErrorCode.RESOURCE_CONFLICT,
                        "A node with this endpoint already exists");
            });
        }
        VpnNode updated = nodes.save(node.withUpdated(request.name(), request.countryCode(),
                request.region(), request.city(), request.publicIp(), request.endpoint(),
                request.capacityMaxPeers(), timeSource.now()));
        audit.record(new AuditEvent(admin.value(), "ADMIN", "NODE_UPDATED", RESOURCE_TYPE_NODE,
                updated.id().value(), null, null, AuditEvent.Outcome.SUCCESS,
                Map.of(), timeSource.now()));
        return updated;
    }

    @Transactional
    public VpnNode transition(UserId admin, NodeId nodeId, NodeStatus target) {
        VpnNode node = get(nodeId);
        VpnNode updated = nodes.save(node.transitionTo(target, timeSource.now()));
        audit.record(new AuditEvent(admin == null ? null : admin.value(),
                admin == null ? "SYSTEM" : "ADMIN",
                target == NodeStatus.DECOMMISSIONED ? "NODE_DECOMMISSIONED" : "NODE_STATE_CHANGED",
                RESOURCE_TYPE_NODE, updated.id().value(), null, null,
                AuditEvent.Outcome.SUCCESS, Map.of(), timeSource.now()));
        meters.counter("node.state.transition", "from", node.status().name(),
                "to", target.name()).increment();
        return updated;
    }
}