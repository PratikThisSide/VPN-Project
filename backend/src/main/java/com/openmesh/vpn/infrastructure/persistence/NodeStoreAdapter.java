package com.openmesh.vpn.infrastructure.persistence;

import com.openmesh.vpn.application.ports.NodeRepositoryPort;
import com.openmesh.vpn.domain.node.NodeId;
import com.openmesh.vpn.domain.node.NodeStatus;
import com.openmesh.vpn.domain.node.VpnNode;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

@Component
public class NodeStoreAdapter implements NodeRepositoryPort {

    private final VpnServerJpaRepository repository;

    public NodeStoreAdapter(VpnServerJpaRepository repository) {
        this.repository = repository;
    }

    @Override
    @Transactional
    public VpnNode save(VpnNode node) {
        VpnServerEntity entity = new VpnServerEntity(node.id().value(), node.name(),
                node.countryCode(), node.region(), node.city(), node.provider(), node.publicIp(),
                node.endpoint(), node.publicKey(), node.interfaceName(), node.subnetCidr(),
                node.dnsServers(), node.status().name(), node.capacityMaxPeers(),
                node.lastHeartbeatAt(), node.createdAt(), node.updatedAt());
        return toDomain(repository.save(entity));
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<VpnNode> findById(NodeId nodeId) {
        return repository.findById(nodeId.value()).map(this::toDomain);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<VpnNode> findByEndpoint(String endpoint) {
        return repository.findByEndpoint(endpoint).map(this::toDomain);
    }

    @Override
    @Transactional(readOnly = true)
    public List<VpnNode> findAll() {
        return repository.findAllByOrderByCreatedAtDesc().stream().map(this::toDomain).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<VpnNode> findByStatus(NodeStatus status) {
        return repository.findByStatusOrderByCreatedAtDesc(status.name())
                .stream().map(this::toDomain).toList();
    }

    private VpnNode toDomain(VpnServerEntity e) {
        return new VpnNode(NodeId.from(e.getId()), e.getName(), e.getCountryCode(), e.getRegion(),
                e.getCity(), e.getProvider(), e.getPublicIp(), e.getEndpoint(), e.getPublicKey(),
                e.getInterfaceName(), e.getSubnetCidr(), e.getDnsServers(),
                NodeStatus.valueOf(e.getStatus()), e.getCapacityMaxPeers(), e.getLastHeartbeatAt(),
                e.getCreatedAt(), e.getUpdatedAt());
    }
}